package com.mathblade.app
import com.mathblade.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Общие элементы экранов. Цвета берутся только из [GameColors]: локальных
 * Color(0xFF…) здесь нет, иначе палитра снова расползётся по файлам.
 */

private val CardSurface = GameColors.surface
private val CardInk = GameColors.ink

@Composable
fun gameCardColors() = CardDefaults.cardColors(
    containerColor = CardSurface,
    contentColor = CardInk
)

/**
 * Unified full-screen background. The old [imageRes] call shape is kept so
 * every existing screen compiles, but the scene is now the single vector
 * atmosphere used by the camp as well. A dark scrim keeps text readable.
 * [regionId] selects the palette (1..5) of the vector scene.
 */
@Composable
fun FullscreenBackground(
    imageRes: Int?,
    modifier: Modifier = Modifier,
    regionId: Int = 1,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        VectorAtmosphere(regionId = regionId, modifier = Modifier.fillMaxSize()) {}
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    listOf(
                        GameColors.background.copy(alpha = 0.70f),
                        GameColors.background.copy(alpha = 0.60f),
                        GameColors.background.copy(alpha = 0.84f)
                    )
                )
            )
        }
        CompositionLocalProvider(LocalContentColor provides GameColors.ink) {
            content()
        }
    }
}

/**
 * An opaque picture inside a rounded card, cropped, on a dark surface.
 * Never used as a transparent sprite over a background.
 */
@Composable
fun FramedImage(
    imageRes: Int?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = gameCardColors()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height.coerceAtMost(96.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (imageRes != null) {
                GearIconFromDrawable(imageRes, modifier = Modifier.size(72.dp))
            } else {
                SilhouetteBox(modifier = Modifier.size(72.dp))
            }
        }
    }
}

/** Procedural fallback when a drawable is missing: a dark figure silhouette. */
@Composable
fun SilhouetteBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(GameColors.surface),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val cx = size.width / 2f
            drawCircle(
                color = GameColors.line,
                radius = size.width * 0.16f,
                center = Offset(cx, size.height * 0.22f)
            )
            drawOval(
                color = GameColors.line,
                topLeft = Offset(cx - size.width * 0.22f, size.height * 0.42f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.52f)
            )
        }
    }
}

/**
 * Ряд сердец героя. Оставлен для совместимости со старыми экранами;
 * боевой HUD использует [HeartTrack] из BattleHud — он рисует сердца путём.
 */
@Composable
fun HeartsRow(lives: Int, maxLives: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        repeat(maxLives.coerceAtLeast(0)) { index ->
            Text(
                text = stringResource(R.string.heart_symbol),
                fontSize = 24.sp,
                color = if (index < lives) GameColors.red else GameColors.line
            )
        }
    }
}

/** Простая полоса здоровья с числом. В бою используется [HpTrack]. */
@Composable
fun HpBar(current: Int, max: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        LinearProgressIndicator(
            progress = { if (max > 0) current.toFloat() / max.toFloat() else 0f },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = GameColors.red,
            trackColor = GameColors.line
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.battle_enemy_hp, current, max),
            style = MaterialTheme.typography.bodyMedium,
            color = GameColors.ink
        )
    }
}

@Composable
fun GoldXpRow(gold: Int, xp: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier) {
        Text(
            text = stringResource(R.string.common_gold, gold),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = GameColors.gold
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = stringResource(R.string.common_xp, xp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = GameColors.success
        )
    }
}

@Composable
fun MenuCard(
    titleRes: Int,
    descRes: Int,
    imageRes: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(Radii.md),
        colors = gameCardColors()
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (imageRes != null) {
                PixelItem(imageRes, modifier = Modifier.size(56.dp))
                Spacer(modifier = Modifier.width(Spacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GameColors.muted
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = GameColors.ink,
        modifier = modifier.padding(vertical = Spacing.sm)
    )
}