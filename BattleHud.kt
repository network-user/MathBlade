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
 * Строительные блоки боевого HUD. Компоненты принимают примитивы, а не
 * BattleSnapshot: их можно проверить предпросмотром и переиспользовать на
 * экране арены. Все цвета собраны здесь, в экранах их нет.
 */

internal val HudInk = Color(0xFF0E0B09)
internal val HudPanel = Color(0xFF191410)
internal val HudPanelSoft = Color(0xFF241C15)
internal val HudLine = Color(0xFF3B2E22)
internal val HudGold = Color(0xFFE6B84A)
internal val HudGoldSoft = Color(0xFFB08A2E)
internal val HudCream = Color(0xFFF2EAD8)
internal val HudMuted = Color(0xFF9C8F79)
internal val HudRed = Color(0xFFC4443A)
internal val HudGreen = Color(0xFF6FB865)
internal val HudBlue = Color(0xFF6D9BD6)

/** Тёмная панель со скруглением и тонкой рамкой. */
@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    accent: Color = HudLine,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HudPanel)
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        content = content
    )
}

/**
 * Полоса здоровья с опциональными засечками фаз. Значение выводится числом:
 * по одной полосе без цифр трудно понять, сколько осталось.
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
                .height(if (boss) 16.dp else 12.dp)
        ) {
            val h = size.height
            val radius = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(color = Color(0xFF2C2620), cornerRadius = radius)
            if (animated > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(HudRed.copy(alpha = 0.95f), Color(0xFFE2705E))
                    ),
                    size = Size(size.width * animated, h),
                    cornerRadius = radius
                )
            }
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.35f),
                cornerRadius = radius,
                style = Stroke(width = 1.5f)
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
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Ряд сердец героя. Каждое сердце рисуется путём, а не глифом шрифта. */
@Composable
internal fun HeartTrack(
    lives: Int,
    maxLives: Int,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(maxLives.coerceAtLeast(0)) { index ->
            val filled = index < lives
            Canvas(modifier = Modifier.size(20.dp)) {
                val w = size.width
                val h = size.height
                val heart = Path().apply {
                    moveTo(w * 0.50f, h * 0.90f)
                    cubicTo(w * 0.06f, h * 0.62f, w * 0.04f, h * 0.24f, w * 0.28f, h * 0.16f)
                    cubicTo(w * 0.42f, h * 0.11f, w * 0.50f, h * 0.24f, w * 0.50f, h * 0.32f)
                    cubicTo(w * 0.50f, h * 0.24f, w * 0.58f, h * 0.11f, w * 0.72f, h * 0.16f)
                    cubicTo(w * 0.96f, h * 0.24f, w * 0.94f, h * 0.62f, w * 0.50f, h * 0.90f)
                    close()
                }
                drawPath(
                    path = heart,
                    color = if (filled) HudRed else Color(0xFF332B24)
                )
                if (filled) {
                    drawPath(
                        path = heart,
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)
                        )
                    )
                }
                drawPath(path = heart, color = Color.Black.copy(alpha = 0.45f), style = Stroke(1.6f))
            }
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
            .clip(RoundedCornerShape(10.dp))
            .background(HudPanelSoft)
            .border(1.dp, HudLine.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = HudMuted, fontSize = 10.sp, maxLines = 1)
        Text(
            text = value,
            color = accent,
            fontSize = 15.sp,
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
            .clip(RoundedCornerShape(12.dp))
            .background(HudPanelSoft)
            .border(
                width = if (active) 2.dp else 1.dp,
                color = if (active) HudGold else HudLine,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = HudMuted, fontSize = 11.sp, maxLines = 1)
        Text(
            text = if (value.isEmpty()) "—" else value,
            color = if (value.isEmpty()) HudMuted else HudCream,
            fontSize = 26.sp,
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
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) accent else HudPanel)
            .border(1.dp, HudLine.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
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
 * Цифровая панель 3×4: цифры, очистка и стирание. Ввод ответа пальцем
 * быстрее системной клавиатуры и не сдвигает панель при появлении.
 */
@Composable
internal fun NumericKeypad(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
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

/** Кнопка действия в нижней панели: крупная, с акцентной заливкой. */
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
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    !enabled -> HudPanel
                    primary -> HudGold
                    else -> HudPanelSoft
                }
            )
            .border(
                1.dp,
                if (primary && enabled) HudGold else HudLine.copy(alpha = 0.7f),
                RoundedCornerShape(12.dp)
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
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
            .height(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(HudPanelSoft)
            .border(1.dp, HudLine, RoundedCornerShape(10.dp))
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
