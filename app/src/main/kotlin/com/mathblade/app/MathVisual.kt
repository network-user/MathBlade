package com.mathblade.app

import com.mathblade.R
import com.mathblade.core.ReasoningStep
import com.mathblade.core.ReasoningStepKind
import com.mathblade.core.SolutionTrace
import com.mathblade.core.VisualKind
import com.mathblade.core.VisualSpec

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private const val MAX_ELEMENTS = 24

private val VisualInk = Color(0xFF12100C)
private val VisualGold = Color(0xFFD9A441)
private val VisualCream = Color(0xFFF2EAD8)
private val VisualPanel = Color(0xFF1E1A14)
private val VisualLine = Color(0xFF6E6250)

/** Segments to draw, with the total used only when the spec has none. */
private fun visualParts(visual: VisualSpec): List<Int> {
    val raw = if (visual.parts.isEmpty()) listOf(visual.total) else visual.parts
    return raw.take(MAX_ELEMENTS).map { it.coerceAtLeast(0) }
}

/** Short resource label for one reasoning step kind. */
fun stepLabelRes(kind: ReasoningStepKind): Int = when (kind) {
    ReasoningStepKind.DECOMPOSE -> R.string.reason_decompose
    ReasoningStepKind.REGROUP -> R.string.reason_regroup
    ReasoningStepKind.REDUCE -> R.string.reason_reduce
    ReasoningStepKind.CHECK -> R.string.reason_check
    ReasoningStepKind.FINAL -> R.string.reason_final
}

/** Hint ids are produced by MathReasoning.traceFor and mirrored 1:1 in strings.xml. */
fun hintRes(hintId: String): Int = when (hintId) {
    "hint_add_breaking" -> R.string.hint_add_breaking
    "hint_sub_counting" -> R.string.hint_sub_counting
    "hint_mul_place" -> R.string.hint_mul_place
    "hint_div_sharing" -> R.string.hint_div_sharing
    "hint_remainder_left" -> R.string.hint_remainder_left
    "hint_power_growth" -> R.string.hint_power_growth
    "hint_sqrt_nearest" -> R.string.hint_sqrt_nearest
    "hint_percent_ten" -> R.string.hint_percent_ten
    "hint_combo_steps" -> R.string.hint_combo_steps
    else -> R.string.hint_add_breaking
}

/**
 * Full reasoning card: steps, a deterministic diagram, a hint and the mastery
 * note. All user-facing text comes from resources owned by the app module.
 */
@Composable
fun MathVisualCard(
    trace: SolutionTrace,
    modifier: Modifier = Modifier,
    showHint: Boolean = true
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = VisualPanel,
            contentColor = VisualCream
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.math_visual_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = VisualGold
            )
            Spacer(modifier = Modifier.height(8.dp))
            ReasonSteps(trace.steps)
            Spacer(modifier = Modifier.height(8.dp))
            VisualCanvas(
                visual = trace.visual,
                modifier = Modifier.fillMaxWidth().height(140.dp)
            )
            if (showHint) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(hintRes(trace.hintId)),
                    style = MaterialTheme.typography.bodySmall,
                    color = VisualCream
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.math_mastery_bonus,
                    (trace.masteryBonus * 100).toInt()
                ),
                style = MaterialTheme.typography.labelMedium,
                color = VisualGold
            )
        }
    }
}

/** Horizontally scrollable chips, one per reasoning step. The final one is gold. */
@Composable
fun ReasonSteps(steps: List<ReasoningStep>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        steps.take(MAX_ELEMENTS).forEach { step ->
            val isFinal = step.kind == ReasoningStepKind.FINAL
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isFinal) VisualGold.copy(alpha = 0.16f) else VisualInk.copy(alpha = 0.55f))
                    .border(
                        width = 1.dp,
                        color = if (isFinal) VisualGold else VisualCream.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Column {
                    Text(
                        text = stringResource(stepLabelRes(step.kind)),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFinal) VisualGold else VisualCream.copy(alpha = 0.75f)
                    )
                    Text(
                        text = step.expression,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (isFinal) VisualGold else VisualCream
                    )
                }
            }
        }
    }
}

/** A deterministic diagram for one visual spec; no Android resources needed. */
@Composable
fun VisualCanvas(visual: VisualSpec, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(VisualPanel)
    ) {
        when (visual.kind) {
            VisualKind.GROUPS -> drawGroups(visual)
            VisualKind.NUMBER_LINE -> drawNumberLine(visual)
            VisualKind.AREA -> drawArea(visual)
            VisualKind.SHARES -> drawShares(visual)
            VisualKind.REMAINDER_SPLIT -> drawRemainderSplit(visual)
            VisualKind.POWER_STACK -> drawPowerStack(visual)
            VisualKind.RADICAL_TREE -> drawRadicalTree(visual)
            VisualKind.PERCENT_SECTOR -> drawPercentSector(visual)
            VisualKind.EXPRESSION_TREE -> drawExpressionTree(visual)
        }
    }
}

/** Hint-only row for inline placement next to the answer field. */
@Composable
fun CompactMathHint(trace: SolutionTrace, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(VisualInk.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .padding(end = 8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(VisualGold)
                .padding(horizontal = 3.dp, vertical = 3.dp)
        )
        Text(
            text = stringResource(hintRes(trace.hintId)),
            style = MaterialTheme.typography.bodySmall,
            color = VisualCream
        )
    }
}

private fun DrawScope.drawGroups(visual: VisualSpec) {
    val rows = visual.groups.coerceIn(1, MAX_ELEMENTS)
    val cols = visual.perGroup.coerceIn(1, MAX_ELEMENTS)
    val radius = minOf(
        (size.width - 16f) / (cols * 2.4f),
        (size.height - 12f) / (rows * 2.4f)
    ).coerceAtLeast(1.5f)
    val step = radius * 2.4f
    val blockWidth = (cols - 1) * step + radius * 2f
    val blockHeight = (rows - 1) * step + radius * 2f
    val startX = (size.width - blockWidth) / 2f + radius
    val startY = (size.height - blockHeight) / 2f + radius
    for (row in 0 until rows) {
        val color = if (row == rows - 1) {
            VisualGold
        } else {
            VisualCream.copy(alpha = 0.72f)
        }
        for (col in 0 until cols) {
            drawCircle(
                color = color,
                radius = radius,
                center = Offset(startX + col * step, startY + row * step)
            )
        }
    }
}

private fun DrawScope.drawNumberLine(visual: VisualSpec) {
    val parts = visualParts(visual)
    val left = 12f
    val right = size.width - 12f
    val y = size.height * 0.55f
    val tick = minOf(size.height * 0.12f, 12f)
    drawLine(VisualLine, Offset(left, y), Offset(right, y), strokeWidth = 2f)
    val sum = parts.sum().coerceAtLeast(1)
    val accent = visual.accentIndex.coerceIn(0, maxOf(0, parts.lastIndex))
    var cumulative = 0
    var startX = left
    parts.forEachIndexed { index, part ->
        cumulative += part
        val endX = left + (right - left) * (cumulative.toFloat() / sum)
        if (index == accent) {
            drawLine(VisualGold, Offset(startX, y), Offset(endX, y), strokeWidth = 10f)
        }
        drawLine(VisualCream, Offset(endX, y - tick), Offset(endX, y + tick), strokeWidth = 1.5f)
        startX = endX
    }
    drawLine(VisualCream, Offset(left, y - tick), Offset(left, y + tick), strokeWidth = 1.5f)
    drawLine(VisualCream, Offset(right, y), Offset(right - 8f, y - 5f), strokeWidth = 1.5f)
    drawLine(VisualCream, Offset(right, y), Offset(right - 8f, y + 5f), strokeWidth = 1.5f)
}

private fun DrawScope.drawArea(visual: VisualSpec) {
    val rows = visual.groups.coerceIn(1, MAX_ELEMENTS)
    val cols = visual.perGroup.coerceIn(1, MAX_ELEMENTS)
    val cell = minOf((size.width - 20f) / cols, (size.height - 20f) / rows).coerceAtLeast(2f)
    val left = (size.width - cell * cols) / 2f
    val top = (size.height - cell * rows) / 2f
    val accent = visual.accentIndex.coerceIn(0, rows * cols - 1)
    for (row in 0 until rows) {
        for (col in 0 until cols) {
            val x = left + col * cell
            val y = top + row * cell
            val cellSize = GeoSize(cell, cell)
            if (row * cols + col == accent) {
                drawRect(
                    color = VisualGold.copy(alpha = 0.85f),
                    topLeft = Offset(x, y),
                    size = cellSize
                )
            }
            drawRect(
                color = VisualCream.copy(alpha = 0.45f),
                topLeft = Offset(x, y),
                size = cellSize,
                style = Stroke(width = 1f)
            )
        }
    }
}

private fun DrawScope.drawShares(visual: VisualSpec) {
    val parts = visualParts(visual)
    val sum = parts.sum().coerceAtLeast(1)
    val diameter = minOf(size.width, size.height) * 0.78f
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val arcSize = GeoSize(diameter, diameter)
    val center = Offset(size.width / 2f, size.height / 2f)
    val accent = visual.accentIndex.coerceIn(0, maxOf(0, parts.lastIndex))
    var angle = -90f
    parts.forEachIndexed { index, part ->
        val sweep = 360f * part / sum
        drawArc(
            color = if (index == accent) {
                VisualGold
            } else {
                VisualCream.copy(alpha = if (index % 2 == 0) 0.26f else 0.16f)
            },
            startAngle = angle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        val radians = Math.toRadians(angle.toDouble()).toFloat()
        drawLine(
            color = VisualInk,
            start = center,
            end = Offset(center.x + cos(radians) * diameter / 2f, center.y + sin(radians) * diameter / 2f),
            strokeWidth = 2f
        )
        angle += sweep
    }
    drawCircle(VisualGold, radius = 3f, center = center)
}

private fun DrawScope.drawRemainderSplit(visual: VisualSpec) {
    val parts = visualParts(visual)
    val sum = parts.sum().coerceAtLeast(1)
    val left = 12f
    val right = size.width - 12f
    val barTop = size.height * 0.35f
    val barHeight = size.height * 0.30f
    var x = left
    parts.forEachIndexed { index, part ->
        val width = (right - left) * part / sum
        val topLeft = Offset(x, barTop)
        val segmentSize = GeoSize(width, barHeight)
        drawRect(
            color = if (index == parts.lastIndex) VisualGold.copy(alpha = 0.85f) else VisualCream.copy(alpha = 0.14f),
            topLeft = topLeft,
            size = segmentSize
        )
        drawRect(
            color = VisualCream.copy(alpha = 0.55f),
            topLeft = topLeft,
            size = segmentSize,
            style = Stroke(width = 1.5f)
        )
        x += width
    }
    drawLine(
        VisualGold,
        Offset(right - 4f, barTop - 6f),
        Offset(right - 4f, barTop + barHeight + 6f),
        strokeWidth = 2f
    )
}

private fun DrawScope.drawPowerStack(visual: VisualSpec) {
    val count = visual.groups.coerceIn(1, MAX_ELEMENTS)
    val minSide = minOf(size.width, size.height) * 0.16f
    val maxSide = minOf(size.width * 0.72f, size.height * 0.52f)
    val sides = (0 until count).map { index ->
        minSide + (maxSide - minSide) * index / maxOf(1, count - 1)
    }
    val totalHeight = sides.sum()
    val scale = minOf(1f, (size.height - 12f) / totalHeight)
    var top = (size.height - totalHeight * scale) / 2f
    sides.forEachIndexed { index, side ->
        val scaled = side * scale
        val topLeft = Offset((size.width - scaled) / 2f, top)
        val square = GeoSize(scaled, scaled)
        val fill = if (index == sides.lastIndex) {
            VisualGold.copy(alpha = 0.85f)
        } else {
            VisualCream.copy(alpha = 0.10f + 0.35f * index / maxOf(1, count - 1))
        }
        drawRect(color = fill, topLeft = topLeft, size = square)
        drawRect(
            color = VisualCream.copy(alpha = 0.6f),
            topLeft = topLeft,
            size = square,
            style = Stroke(width = 1.2f)
        )
        top += scaled
    }
}

private fun DrawScope.drawRadicalTree(visual: VisualSpec) {
    val branches = visual.groups.coerceIn(1, MAX_ELEMENTS)
    val centerX = size.width / 2f
    val baseY = size.height * 0.80f
    val topY = size.height * 0.20f
    drawLine(VisualCream, Offset(centerX, baseY), Offset(centerX, topY), strokeWidth = 2.5f)
    drawLine(
        VisualCream,
        Offset(centerX, topY),
        Offset(centerX - size.width * 0.10f, topY + size.height * 0.10f),
        strokeWidth = 2.5f
    )
    val maxRadius = minOf(size.width * 0.42f, size.height * 0.50f)
    for (index in 0 until branches) {
        val radius = maxRadius * (1f - index.toFloat() / (branches + 1))
        drawArc(
            color = if (index == branches - 1) VisualGold else VisualCream.copy(alpha = 0.45f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(centerX - radius, baseY - radius),
            size = GeoSize(radius * 2f, radius * 2f),
            style = Stroke(width = 2f)
        )
    }
    drawCircle(VisualGold, radius = 4f, center = Offset(centerX, baseY))
}

private fun DrawScope.drawPercentSector(visual: VisualSpec) {
    val parts = visualParts(visual)
    val sum = parts.sum().coerceAtLeast(1)
    val fraction = (parts.firstOrNull() ?: 0).toFloat() / sum
    val diameter = minOf(size.width, size.height) * 0.78f
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val arcSize = GeoSize(diameter, diameter)
    val center = Offset(size.width / 2f, size.height / 2f)
    drawArc(
        color = VisualCream.copy(alpha = 0.18f),
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = true,
        topLeft = topLeft,
        size = arcSize
    )
    drawArc(
        color = VisualGold.copy(alpha = 0.85f),
        startAngle = -90f,
        sweepAngle = 360f * fraction,
        useCenter = true,
        topLeft = topLeft,
        size = arcSize
    )
    drawArc(
        color = VisualCream.copy(alpha = 0.30f),
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = 6f)
    )
    drawArc(
        color = VisualGold,
        startAngle = -90f,
        sweepAngle = 360f * fraction,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = 6f)
    )
    val innerRadius = diameter * 0.22f
    drawCircle(color = VisualPanel, radius = innerRadius, center = center)
    drawCircle(
        color = VisualCream.copy(alpha = 0.3f),
        radius = innerRadius,
        center = center,
        style = Stroke(width = 1.5f)
    )
}

private fun DrawScope.drawExpressionTree(visual: VisualSpec) {
    val parts = visualParts(visual).take(8)
    if (parts.isEmpty()) return
    val root = Offset(size.width / 2f, size.height * 0.22f)
    val leafY = size.height * 0.78f
    val margin = 18f
    val span = (size.width - margin * 2f).coerceAtLeast(0f)
    val accent = visual.accentIndex.coerceIn(0, parts.lastIndex)
    val leaves = parts.indices.map { index ->
        Offset(margin + span * (index.toFloat() / maxOf(1, parts.lastIndex)), leafY)
    }
    leaves.forEachIndexed { index, leaf ->
        drawLine(
            color = if (index == accent) VisualGold else VisualCream.copy(alpha = 0.45f),
            start = root,
            end = leaf,
            strokeWidth = if (index == accent) 2.5f else 1.2f
        )
    }
    leaves.forEachIndexed { index, leaf ->
        drawCircle(
            color = if (index == accent) VisualGold else VisualCream.copy(alpha = 0.8f),
            radius = 7f,
            center = leaf
        )
        drawCircle(color = VisualPanel, radius = 2.5f, center = leaf)
    }
    drawCircle(color = VisualGold, radius = 11f, center = root)
    drawCircle(color = VisualPanel, radius = 4f, center = root)
}
