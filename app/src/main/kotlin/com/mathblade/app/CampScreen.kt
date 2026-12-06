package com.mathblade.app
import com.mathblade.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.RegionDef
import com.mathblade.core.Titles
import com.mathblade.core.World

private val HudOverlap = 28.dp

@Composable
fun CampScreen(vm: GameViewModel, navController: NavController) {
    val save by vm.save.collectAsState()
    val currentQuest = vm.currentQuestId()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF12100C))
            .verticalScroll(rememberScrollState())
    ) {
        CampHeroHeader(save.armorId, save.equippedSword)
        Column(
            modifier = Modifier
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.md)
                .offset(y = (-HudOverlap))
        ) {
            CampHudStrip(
                title = stringResource(
                    R.string.camp_hero_title,
                    stringResource(titleNameRes(Titles.titleFor(save.totalDamage)))
                ),
                gold = save.gold,
                xp = save.xp,
                quest = if (currentQuest != null) {
                    stringResource(questNameRes(currentQuest))
                } else {
                    stringResource(R.string.camp_no_quest)
                }
            )

            Spacer(modifier = Modifier.height(Spacing.lg))
            SectionTitle(stringResource(R.string.camp_regions))
            RegionGrid(
                regions = World.regions,
                unlockedRegion = save.unlockedRegion,
                onGate = { regionId ->
                    vm.startBattle(regionId)
                    navController.navigate("battle/$regionId")
                }
            )

            Spacer(modifier = Modifier.height(Spacing.lg))
            SectionTitle(stringResource(R.string.camp_forge))
            ServiceGrid(
                services = listOf(
                    ServiceTile(
                        icon = ServiceIcon.FORGE,
                        title = stringResource(R.string.camp_forge),
                        desc = stringResource(R.string.camp_forge_desc),
                        route = "forge",
                        navController = navController
                    ),
                    ServiceTile(
                        icon = ServiceIcon.BOARD,
                        title = stringResource(R.string.camp_board),
                        desc = stringResource(R.string.camp_board_desc),
                        route = "quests",
                        navController = navController
                    )
                )
            )

            Spacer(modifier = Modifier.height(Spacing.lg))
            SectionTitle(stringResource(R.string.camp_chest))
            ServiceGrid(
                services = listOf(
                    ServiceTile(
                        icon = ServiceIcon.CHEST,
                        title = stringResource(R.string.camp_chest),
                        desc = stringResource(R.string.camp_chest_desc),
                        route = "chest",
                        navController = navController
                    ),
                    ServiceTile(
                        icon = ServiceIcon.HALL,
                        title = stringResource(R.string.camp_hall),
                        desc = stringResource(R.string.camp_hall_desc),
                        route = "hall",
                        navController = navController
                    ),
                    ServiceTile(
                        icon = ServiceIcon.DAILY,
                        title = stringResource(R.string.camp_daily),
                        desc = stringResource(R.string.camp_daily_desc),
                        route = "daily",
                        navController = navController
                    ),
                    ServiceTile(
                        icon = ServiceIcon.SETTINGS,
                        title = stringResource(R.string.camp_settings),
                        desc = stringResource(R.string.camp_settings_desc),
                        route = "settings",
                        navController = navController
                    )
                )
            )
            Spacer(modifier = Modifier.height(Spacing.xl))
        }
    }
}

/** Fixed vector hero with a bottom scrim so the overlapping HUD stays legible. */
@Composable
private fun CampHeroHeader(armorId: String, swordId: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .statusBarsPadding()
    ) {
        VectorAtmosphere(regionId = 1, modifier = Modifier.fillMaxSize()) {
            LivingHero(
                armorId = armorId,
                swordId = swordId,
                animation = CombatAnimationState.IDLE,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0x9912100C), Color(0xFF12100C)),
                    startY = size.height * 0.5f
                )
            )
        }
    }
}

/** Compact status card overlapping the hero bottom. */
@Composable
private fun CampHudStrip(title: String, gold: Int, xp: Int, quest: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radii.md),
        colors = gameCardColors(),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(
                text = stringResource(R.string.camp_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = GameColors.muted
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(modifier = Modifier.fillMaxWidth()) {
                HudChip(
                    label = stringResource(R.string.camp_gold_label),
                    value = stringResource(R.string.common_gold, gold),
                    color = GameColors.gold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                HudChip(
                    label = stringResource(R.string.camp_xp_label),
                    value = stringResource(R.string.common_xp, xp),
                    color = GameColors.success,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.camp_current_quest),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = quest,
                style = MaterialTheme.typography.bodyMedium,
                color = GameColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HudChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.sm))
            .background(GameColors.surfaceVariant)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GameColors.dim)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

/** Two-column responsive grid of regions. */
@Composable
private fun RegionGrid(
    regions: List<RegionDef>,
    unlockedRegion: Int,
    onGate: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        regions.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                pair.forEach { region ->
                    RegionCard(
                        region = region,
                        locked = region.id > unlockedRegion,
                        onGate = onGate,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RegionCard(
    region: RegionDef,
    locked: Boolean,
    onGate: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(Radii.md),
        colors = gameCardColors()
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(regionNameRes(region.id)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (locked) R.string.camp_region_locked else R.string.camp_region_open
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (locked) GameColors.danger else GameColors.success
                )
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(
                    R.string.camp_region_boss,
                    stringResource(monsterNameRes(region.boss.id))
                ),
                style = MaterialTheme.typography.bodySmall,
                color = GameColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.battle_difficulty_label,
                    stringResource(difficultyNameRes(region.difficulty))
                ),
                style = MaterialTheme.typography.bodySmall,
                color = GameColors.ink
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Button(
                onClick = { onGate(region.id) },
                enabled = !locked,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(Radii.sm),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GameColors.gold,
                    contentColor = Color.Black,
                    disabledContainerColor = GameColors.surfaceVariant,
                    disabledContentColor = GameColors.dim
                )
            ) {
                Text(stringResource(R.string.camp_gate))
            }
        }
    }
}

private enum class ServiceIcon { FORGE, BOARD, CHEST, HALL, DAILY, SETTINGS }

private data class ServiceTile(
    val icon: ServiceIcon,
    val title: String,
    val desc: String,
    val route: String,
    val navController: NavController
)

/** Two-column grid of compact service tiles with drawn vector glyphs. */
@Composable
private fun ServiceGrid(services: List<ServiceTile>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        services.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                pair.forEach { service ->
                    ServiceTileCard(service, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ServiceTileCard(tile: ServiceTile, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clickable(onClick = { tile.navController.navigate(tile.route) })
            .semantics { contentDescription = tile.title },
        shape = RoundedCornerShape(Radii.md),
        colors = gameCardColors()
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ServiceGlyph(
                icon = tile.icon,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(Radii.sm))
                    .background(GameColors.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tile.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = GameColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Simple vector glyphs, each with a distinct silhouette for scanability. */
@Composable
private fun ServiceGlyph(icon: ServiceIcon, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        drawServiceIcon(icon)
    }
}

private fun DrawScope.drawServiceIcon(icon: ServiceIcon) {
    val ink = GameColors.gold
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.07f)
    when (icon) {
        ServiceIcon.FORGE -> {
            drawLine(ink, Offset(cx - w * 0.22f, cy + h * 0.22f), Offset(cx + w * 0.22f, cy + h * 0.22f), stroke.width)
            drawLine(ink, Offset(cx, cy - h * 0.28f), Offset(cx, cy + h * 0.22f), stroke.width)
            drawLine(ink, Offset(cx - w * 0.18f, cy - h * 0.1f), Offset(cx + w * 0.18f, cy - h * 0.1f), stroke.width)
        }
        ServiceIcon.BOARD -> {
            drawRect(ink, topLeft = Offset(w * 0.18f, h * 0.22f), size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.56f), style = stroke)
            repeat(3) { i ->
                drawLine(ink, Offset(w * 0.3f, h * (0.38f + i * 0.14f)), Offset(w * 0.7f, h * (0.38f + i * 0.14f)), stroke.width)
            }
        }
        ServiceIcon.CHEST -> {
            drawRect(ink, topLeft = Offset(w * 0.16f, h * 0.38f), size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.4f), style = stroke)
            drawLine(ink, Offset(w * 0.16f, h * 0.5f), Offset(w * 0.84f, h * 0.5f), stroke.width)
            drawCircle(ink, w * 0.06f, Offset(cx, h * 0.56f))
        }
        ServiceIcon.HALL -> {
            drawLine(ink, Offset(w * 0.2f, h * 0.7f), Offset(w * 0.2f, h * 0.38f), stroke.width)
            drawLine(ink, Offset(w * 0.8f, h * 0.7f), Offset(w * 0.8f, h * 0.38f), stroke.width)
            drawLine(ink, Offset(w * 0.14f, h * 0.38f), Offset(cx, h * 0.18f), stroke.width)
            drawLine(ink, Offset(cx, h * 0.18f), Offset(w * 0.86f, h * 0.38f), stroke.width)
            drawLine(ink, Offset(w * 0.14f, h * 0.7f), Offset(w * 0.86f, h * 0.7f), stroke.width)
        }
        ServiceIcon.DAILY -> {
            drawCircle(ink, w * 0.3f, Offset(cx, cy), style = stroke)
            drawLine(ink, Offset(cx, cy), Offset(cx, cy - h * 0.18f), stroke.width)
            drawLine(ink, Offset(cx, cy), Offset(cx + w * 0.14f, cy + h * 0.08f), stroke.width)
        }
        ServiceIcon.SETTINGS -> {
            drawCircle(ink, w * 0.12f, Offset(cx, cy), style = stroke)
            repeat(6) { i ->
                val a = i * Math.PI.toFloat() / 3f
                val x1 = cx + kotlin.math.cos(a) * w * 0.22f
                val y1 = cy + kotlin.math.sin(a) * h * 0.22f
                val x2 = cx + kotlin.math.cos(a) * w * 0.34f
                val y2 = cy + kotlin.math.sin(a) * h * 0.34f
                drawLine(ink, Offset(x1, y1), Offset(x2, y2), stroke.width)
            }
        }
    }
}
