package com.mathblade.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Строительные блоки боевого интерфейса.
 *
 * Все компоненты принимают примитивы, а не BattleSnapshot: их можно
 * переставлять на экране, не задевая логику боя. Цвета — псевдонимы
 * токенов [GameColors], палитра живёт в Theme.kt.
 *
 * Толщина и скругления подобраны под «мультяшный» вид: толстая обводка,
 * крупные радиусы, мягкая тень под панелью.
 */

internal val HudInk = GameColors.background
internal val HudPanel = GameColors.panel
internal val HudPanelSoft = GameColors.panelSoft
internal val HudLine = GameColors.line
internal val HudGold = GameColors.gold
internal val HudGoldSoft = GameColors.goldDeep
internal val HudCream = GameColors.ink
internal val HudMuted = GameColors.dim
internal val HudRed = GameColors.red
internal val HudGreen = GameColors.green
internal val HudBlue = GameColors.blue

/** Радиус плавающих панелей: крупнее обычного, чтобы читалось «карточкой». */
private val PanelRadius = 22.dp

/**
 * Плавающая панель поверх сцены: полупрозрачная подложка, толстая
 * обводка и мягкая тень. Именно она отделяет интерфейс от боя.
 */
@Composable
internal fun FloatingPanel(
    modifier: Modifier = Modifier,
    alpha: Float = 0.92f,
    accent: Color = HudLine,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .shadow(elevation = 14.dp, shape = RoundedCornerShape(PanelRadius), clip = false)
            .clip(RoundedCornerShape(PanelRadius))
            .background(HudPanel.copy(alpha = alpha))
            .border(2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(PanelRadius))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

/** Тёмная панель внутри карточки: группирует блок без второй тени. */
@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    accent: Color = HudLine,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HudPanelSoft.copy(alpha = 0.75f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        content = content
    )
}

/**
 * Полоса здоровья врага с засечками фаз. Полоса «мультяшная»: толстая,
 * со светлой кромкой сверху и тёмной обводкой.
 */
@Composable
internal fun HpTrack(
    current: Int,
    max: Int,
    modifier: Modifier = Modifier,
    markers: List<Float> = emptyList(),
    boss: Boolean = false,
    showValue: Boolean = true
) {
    val fraction = if (max > 0) (current.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(280),
        label = "hp"
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (boss) 18.dp else 14.dp)
        ) {
            val h = size.height
            val radius = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(color = Color(0xFF2C2620), cornerRadius = radius)
            if (animated > 0f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFE2705E), HudRed)
                    ),
                    size = Size(size.width * animated, h),
                    cornerRadius = radius
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.55f
                    ),
                    size = Size(size.width * animated, h * 0.55f),
                    cornerRadius = radius
                )
            }
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.5f),
                cornerRadius = radius,
                style = Stroke(width = 2f)
            )
            markers.forEach { marker ->
                val x = size.width * marker.coerceIn(0f, 1f)
                drawLine(
                    color = HudGold.copy(alpha = 0.9f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 2.5f
                )
            }
        }
        if (showValue) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "$current / $max",
                color = HudMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Ряд сердец героя: сердце рисуется путём, с блеском и обводкой. */
@Composable
internal fun HeartTrack(
    lives: Int,
    maxLives: Int,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(maxLives.coerceAtLeast(0)) { index ->
            val filled = index < lives
            Canvas(modifier = Modifier.size(21.dp)) {
                val w = size.width
                val h = size.height
                val heart = Path().apply {
                    moveTo(w * 0.50f, h * 0.92f)
                    cubicTo(w * 0.04f, h * 0.62f, w * 0.02f, h * 0.22f, w * 0.28f, h * 0.14f)
                    cubicTo(w * 0.42f, h * 0.09f, w * 0.50f, h * 0.23f, w * 0.50f, h * 0.32f)
                    cubicTo(w * 0.50f, h * 0.23f, w * 0.58f, h * 0.09f, w * 0.72f, h * 0.14f)
                    cubicTo(w * 0.98f, h * 0.22f, w * 0.96f, h * 0.62f, w * 0.50f, h * 0.92f)
                    close()
                }
                drawPath(
                    path = heart,
                    color = if (filled) HudRed else Color(0xFF352C25)
                )
                if (filled) {
                    drawPath(
                        path = heart,
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                        )
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = w * 0.07f,
                        center = Offset(w * 0.34f, h * 0.34f)
                    )
                }
                drawPath(path = heart, color = Color.Black.copy(alpha = 0.55f), style = Stroke(1.8f))
            }
        }
    }
}

/** Точки-индикатор зарядов: заполненные светятся золотом. */
@Composable
internal fun MeterDots(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    accent: Color = HudGold
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total.coerceAtLeast(1)) { index ->
            val on = index < filled
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (on) accent else Color(0xFF352C25))
            )
        }
    }
}

/** Небольшая плашка «подпись — значение» для статистики боя. */
@Composable
internal fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = HudGold
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(HudPanelSoft.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = HudMuted, fontSize = 9.sp, maxLines = 1)
        Text(
            text = value,
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Экран-дисплей для введённого числа. Активный получает золотую рамку. */
@Composable
internal fun AnswerDisplay(
    value: String,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HudPanelSoft)
            .border(
                width = if (active) 2.5.dp else 1.dp,
                color = if (active) HudGold else HudLine,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(text = label, color = HudMuted, fontSize = 10.sp, maxLines = 1)
        Text(
            text = if (value.isEmpty()) "—" else value,
            color = if (value.isEmpty()) HudMuted else HudCream,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Одна клавиша цифровой панели. */
@Composable
internal fun KeypadKey(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = HudPanelSoft,
    contentColor: Color = HudCream,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) accent else HudPanel)
            .border(1.dp, HudLine.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) contentColor else HudMuted,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Цифровая панель 3×4. Ввод пальцем быстрее системной клавиатуры и не
 * сдвигает панель при появлении.
 */
@Composable
internal fun NumericKeypad(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                for (digit in row) {
                    KeypadKey(
                        label = digit.toString(),
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onDigit(digit) }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            KeypadKey(
                label = "C",
                enabled = enabled,
                modifier = Modifier.weight(1f),
                accent = HudPanel,
                contentColor = HudMuted,
                onClick = onClear
            )
            KeypadKey(
                label = "0",
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onDigit('0') }
            )
            KeypadKey(
                label = "←",
                enabled = enabled,
                modifier = Modifier.weight(1f),
                accent = HudPanel,
                contentColor = HudMuted,
                onClick = onBackspace
            )
        }
    }
}

/** Кнопка действия: крупная, с акцентной заливкой и обводкой. */
@Composable
internal fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    !enabled -> HudPanel
                    primary -> HudGold
                    else -> HudPanelSoft
                }
            )
            .border(
                2.dp,
                when {
                    !enabled -> HudLine.copy(alpha = 0.6f)
                    primary -> Color(0xFFFFD98A)
                    else -> HudLine.copy(alpha = 0.9f)
                },
                RoundedCornerShape(14.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> HudMuted
                primary -> HudInk
                else -> HudCream
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Компактная кнопка-сегмент: для школ, сложности и действий. */
@Composable
internal fun ChipButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = HudGold,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                when {
                    !enabled -> HudPanel.copy(alpha = 0.6f)
                    selected -> accent.copy(alpha = 0.22f)
                    else -> HudPanelSoft.copy(alpha = 0.7f)
                }
            )
            .border(
                if (selected) 2.dp else 1.dp,
                when {
                    !enabled -> HudLine.copy(alpha = 0.4f)
                    selected -> accent
                    else -> HudLine.copy(alpha = 0.7f)
                },
                RoundedCornerShape(11.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> HudMuted.copy(alpha = 0.55f)
                selected -> accent
                else -> HudCream.copy(alpha = 0.85f)
            },
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** Выбор одного из вариантов ответа: крупные кнопки, без прокрутки. */
@Composable
internal fun ChoiceButton(
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(HudPanelSoft)
            .border(1.5.dp, HudLine, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value,
            color = if (enabled) HudCream else HudMuted,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
