package com.mathblade.app
import com.mathblade.R

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mathblade.core.Contracts
import com.mathblade.core.Equipment
import com.mathblade.core.Forge
import com.mathblade.core.ForgeResult
import com.mathblade.core.Quests
import com.mathblade.core.Training
import com.mathblade.core.todayInMoscow

/**
 * Общий каркас вложенного экрана: отступ под строку статуса, кнопка «Назад»
 * в верхней строке рядом с заголовком и прокрутка содержимого.
 *
 * Раньше каркас не имел statusBarsPadding, и на всех вложенных экранах
 * заголовок с кнопкой уезжали под часы и батарею.
 */
@Composable
private fun ScreenColumn(titleRes: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(top = Spacing.sm, bottom = Spacing.xl)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = GameColors.ink,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            OutlinedButton(onClick = onBack) {
                Text(stringResource(R.string.common_back), color = GameColors.gold)
            }
        }
        Spacer(modifier = Modifier.height(Spacing.md))
        content()
    }
}

// ---- Quest log ----

@Composable
fun QuestLogScreen(vm: GameViewModel, navController: NavController) {
    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.quest_log_title, onBack = { navController.popBackStack() }) {
            SectionTitle(stringResource(R.string.quest_main_title))
            for (quest in Quests.mainQuests) {
                QuestRow(quest.id, vm.isQuestCompleted(quest.id))
            }
            SectionTitle(stringResource(R.string.quest_side_title))
            for (quest in Quests.sideQuests) {
                QuestRow(quest.id, vm.isQuestCompleted(quest.id))
            }
            SectionTitle(stringResource(R.string.quest_contracts_title))
            for (contract in Contracts.all) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = gameCardColors()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Text(stringResource(contractNameRes(contract.id)), color = GameColors.ink)
                        Text(
                            text = stringResource(R.string.contract_reward),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GameColors.muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestRow(questId: String, done: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = gameCardColors()
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(questNameRes(questId)),
                color = GameColors.ink,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(if (done) R.string.quest_done else R.string.quest_active),
                color = if (done) GameColors.success else GameColors.gold,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ---- Daily challenge ----

@Composable
fun DailyScreen(vm: GameViewModel, navController: NavController) {
    val save by vm.save.collectAsState()
    val daily by vm.daily.collectAsState()
    val context = LocalContext.current
    val today = todayInMoscow()
    val canStart = save.daily.canStartToday(today)

    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.daily_title, onBack = { navController.popBackStack() }) {
            val state = daily
            when {
                state == null -> {
                    Text(text = stringResource(R.string.daily_desc), color = GameColors.ink)
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Text(
                        text = stringResource(
                            R.string.daily_difficulty_label,
                            stringResource(difficultyNameRes(Training.unlockedDifficulty(save.xp)))
                        ),
                        color = GameColors.muted
                    )
                    SectionTitle(stringResource(R.string.daily_errands_title))
                    for (errand in vm.errandsToday()) {
                        Text(
                            text = "• " + stringResource(errandNameRes(errand)),
                            color = GameColors.ink,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(Spacing.lg))
                    if (canStart) {
                        ActionButton(
                            label = stringResource(R.string.daily_start),
                            primary = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { vm.startDaily() }
                        )
                    } else {
                        Text(text = stringResource(R.string.daily_already_done), color = GameColors.muted)
                    }
                }
                state.finished -> {
                    Text(
                        text = stringResource(R.string.daily_finished_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = GameColors.gold
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Text(text = stringResource(R.string.daily_finished_text, state.score), color = GameColors.ink)
                    Spacer(modifier = Modifier.height(Spacing.lg))
                    ActionButton(
                        label = stringResource(R.string.common_to_camp),
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            vm.closeDaily()
                            navController.popBackStack()
                        }
                    )
                }
                else -> {
                    Text(
                        text = stringResource(R.string.daily_progress, state.index + 1),
                        color = GameColors.muted
                    )
                    Text(
                        text = stringResource(R.string.daily_score, state.score),
                        color = GameColors.gold,
                        fontWeight = FontWeight.Bold
                    )
                    val problem = state.problem
                    if (problem != null) {
                        Spacer(modifier = Modifier.height(Spacing.md))
                        Text(
                            text = formatProblem(context, problem),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = GameColors.ink
                        )
                        Spacer(modifier = Modifier.height(Spacing.md))
                        AnswerPanel(
                            mode = com.mathblade.core.AnswerMode.NUMPAD,
                            problem = problem,
                            options = emptyList(),
                            steps = emptyList(),
                            targetStepIndex = -1,
                            enabled = true,
                            onSubmitText = { a, q, r -> vm.submitDailyAnswer(a, q, r) },
                            onSubmitValue = { }
                        )
                    }
                }
            }
        }
    }
}

// ---- Forge ----

@Composable
fun ForgeScreen(vm: GameViewModel, navController: NavController) {
    val save by vm.save.collectAsState()
    val forge by vm.forge.collectAsState()
    val context = LocalContext.current

    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.forge_title, onBack = { navController.popBackStack() }) {
            val state = forge
            if (state == null) {
                Text(text = stringResource(R.string.forge_desc), color = GameColors.ink)
                SectionTitle(stringResource(R.string.forge_choose_sword))
                for (sword in Equipment.swords) {
                    val level = save.forgeLevels[sword.id] ?: 0
                    val owned = vm.isSwordOwned(sword.id)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = gameCardColors()
                    ) {
                        Column(modifier = Modifier.padding(Spacing.md)) {
                            FramedImage(
                                imageRes = swordDrawableRes(sword.id),
                                contentDescription = stringResource(swordNameRes(sword.id)),
                                height = 120.dp
                            )
                            Spacer(modifier = Modifier.height(Spacing.sm))
                            Text(
                                text = stringResource(swordNameRes(sword.id)),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = GameColors.ink
                            )
                            Text(text = stringResource(swordDescRes(sword.id)), color = GameColors.muted)
                            Text(text = stringResource(R.string.forge_level, level), color = GameColors.ink)
                            Text(
                                text = stringResource(
                                    R.string.sword_multiplier,
                                    sword.effectiveMultiplier(level).toString()
                                ),
                                color = GameColors.gold
                            )
                            if (!owned) {
                                Text(
                                    text = stringResource(
                                        R.string.sword_obtained_region,
                                        sword.regionObtained
                                    ),
                                    color = GameColors.danger
                                )
                            } else if (level >= Forge.MAX_LEVEL) {
                                Text(text = stringResource(R.string.forge_max_level), color = GameColors.success)
                            } else {
                                Spacer(modifier = Modifier.height(Spacing.sm))
                                Text(
                                    text = stringResource(
                                        R.string.forge_price,
                                        Forge.forgePrice(sword, level)
                                    ),
                                    color = GameColors.muted
                                )
                                Spacer(modifier = Modifier.height(Spacing.xs))
                                ActionButton(
                                    label = stringResource(R.string.forge_start),
                                    primary = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { vm.startForge(sword.id) }
                                )
                            }
                        }
                    }
                }
            } else {
                val sword = Equipment.swordById(state.swordId)
                if (sword != null) {
                    Text(
                        text = stringResource(
                            R.string.forge_school,
                            sword.typeBonusPercent.keys.firstOrNull()?.let {
                                stringResource(operationNameRes(it))
                            } ?: stringResource(operationNameRes(com.mathblade.core.Operation.ADD))
                        ),
                        color = GameColors.ink
                    )
                }
                Text(text = stringResource(R.string.forge_need_correct, state.attempt.correctCount), color = GameColors.success)
                Text(text = stringResource(R.string.forge_wrong, state.attempt.wrongCount), color = GameColors.danger)
                Text(text = stringResource(R.string.forge_price, state.price), color = GameColors.muted)
                when (state.finished) {
                    ForgeResult.SUCCESS -> {
                        Spacer(modifier = Modifier.height(Spacing.md))
                        Text(
                            text = stringResource(R.string.forge_success, state.attempt.targetLevel),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = GameColors.success
                        )
                        Spacer(modifier = Modifier.height(Spacing.md))
                        ActionButton(
                            label = stringResource(R.string.common_to_camp),
                            primary = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { vm.cancelForge() }
                        )
                    }
                    ForgeResult.FAILED -> {
                        Spacer(modifier = Modifier.height(Spacing.md))
                        Text(
                            text = stringResource(R.string.forge_failed),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = GameColors.danger
                        )
                        Spacer(modifier = Modifier.height(Spacing.md))
                        ActionButton(
                            label = stringResource(R.string.common_to_camp),
                            primary = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { vm.cancelForge() }
                        )
                    }
                    ForgeResult.IN_PROGRESS -> {
                        val problem = state.problem
                        if (problem != null) {
                            Spacer(modifier = Modifier.height(Spacing.md))
                            Text(
                                text = formatProblem(context, problem),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = GameColors.ink
                            )
                            if (state.lastCorrect != null) {
                                Text(
                                    text = stringResource(
                                        if (state.lastCorrect) R.string.battle_correct else R.string.battle_wrong
                                    ),
                                    color = if (state.lastCorrect) GameColors.success else GameColors.danger
                                )
                            }
                            Spacer(modifier = Modifier.height(Spacing.md))
                            AnswerPanel(
                                mode = com.mathblade.core.AnswerMode.NUMPAD,
                                problem = problem,
                                options = emptyList(),
                                steps = emptyList(),
                                targetStepIndex = -1,
                                enabled = true,
                                onSubmitText = { a, q, r -> vm.submitForgeAnswer(a, q, r) },
                                onSubmitValue = { }
                            )
                        }
                        Spacer(modifier = Modifier.height(Spacing.md))
                        ActionButton(
                            label = stringResource(R.string.forge_cancel),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { vm.cancelForge() }
                        )
                    }
                }
            }
        }
    }
}

// ---- Chest ----

@Composable
fun ChestScreen(vm: GameViewModel, navController: NavController) {
    val save by vm.save.collectAsState()
    val ownedArmors by vm.ownedArmors.collectAsState()
    val ownedAmulets by vm.ownedAmulets.collectAsState()

    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.chest_title, onBack = { navController.popBackStack() }) {
            GoldXpRow(gold = save.gold, xp = save.xp)

            SectionTitle(stringResource(R.string.chest_record_title))
            Text(text = stringResource(R.string.chest_record_text), color = GameColors.ink)
            Spacer(modifier = Modifier.height(Spacing.sm))
            ActionButton(
                label = stringResource(R.string.chest_record_claim),
                enabled = save.hallOfFame.isNotEmpty() && "chest_record" !in save.completedQuests,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { vm.claimRecordChest() }
            )

            SectionTitle(stringResource(R.string.chest_sword_slot))
            for (sword in Equipment.swords) {
                val owned = vm.isSwordOwned(sword.id)
                val equipped = save.equippedSword == sword.id
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = gameCardColors()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        FramedImage(
                            imageRes = swordDrawableRes(sword.id),
                            contentDescription = stringResource(swordNameRes(sword.id)),
                            height = 100.dp
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        Text(text = stringResource(swordNameRes(sword.id)), color = GameColors.ink)
                        Text(
                            text = if (owned) {
                                stringResource(R.string.chest_owned)
                            } else {
                                stringResource(R.string.sword_not_owned)
                            },
                            color = if (owned) GameColors.success else GameColors.muted
                        )
                        if (equipped) {
                            Text(text = stringResource(R.string.chest_equipped), color = GameColors.gold)
                        } else if (owned) {
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            ActionButton(
                                label = stringResource(R.string.chest_equip),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.equipSword(sword.id) }
                            )
                        }
                    }
                }
            }

            SectionTitle(stringResource(R.string.chest_armor_slot))
            for (armor in Equipment.armors) {
                val owned = armor.id in ownedArmors
                val equipped = save.armorId == armor.id
                val locked = armor.requiredRegionCleared > 0 &&
                    save.unlockedRegion <= armor.requiredRegionCleared
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = gameCardColors()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        FramedImage(
                            imageRes = armorDrawableRes(armor.id),
                            contentDescription = stringResource(armorNameRes(armor.id)),
                            height = 100.dp
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        Text(text = stringResource(armorNameRes(armor.id)), color = GameColors.ink)
                        Text(text = stringResource(armorDescRes(armor.id)), color = GameColors.muted)
                        Text(text = stringResource(R.string.armor_lives, armor.maxLives), color = GameColors.gold)
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        when {
                            equipped -> Text(
                                text = stringResource(R.string.chest_equipped),
                                color = GameColors.gold
                            )
                            owned -> ActionButton(
                                label = stringResource(R.string.chest_equip),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.equipArmor(armor.id) }
                            )
                            locked -> Text(
                                text = stringResource(
                                    R.string.chest_locked_region,
                                    armor.requiredRegionCleared
                                ),
                                color = GameColors.danger
                            )
                            else -> ActionButton(
                                label = stringResource(R.string.chest_buy, armor.price),
                                primary = save.gold >= armor.price,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.buyArmor(armor.id) }
                            )
                        }
                    }
                }
            }

            SectionTitle(stringResource(R.string.chest_amulet_slot))
            for (amulet in Equipment.amulets) {
                val owned = amulet.id in ownedAmulets
                val equipped = save.amuletId == amulet.id
                val locked = amulet.requiredRegionCleared > 0 &&
                    save.unlockedRegion <= amulet.requiredRegionCleared
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = gameCardColors()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        FramedImage(
                            imageRes = amuletDrawableRes(amulet.id),
                            contentDescription = stringResource(amuletNameRes(amulet.id)),
                            height = 100.dp
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        Text(text = stringResource(amuletNameRes(amulet.id)), color = GameColors.ink)
                        Text(text = stringResource(amuletDescRes(amulet.id)), color = GameColors.muted)
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        when {
                            equipped -> ActionButton(
                                label = stringResource(R.string.chest_equipped),
                                primary = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.equipAmulet(amulet.id) }
                            )
                            owned -> ActionButton(
                                label = stringResource(R.string.chest_equip),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.equipAmulet(amulet.id) }
                            )
                            locked -> Text(
                                text = stringResource(
                                    R.string.chest_locked_region,
                                    amulet.requiredRegionCleared
                                ),
                                color = GameColors.danger
                            )
                            else -> ActionButton(
                                label = stringResource(R.string.chest_buy, amulet.price),
                                primary = save.gold >= amulet.price,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { vm.buyAmulet(amulet.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- Hall of Fame ----

@Composable
fun HallScreen(vm: GameViewModel, navController: NavController) {
    val save by vm.save.collectAsState()

    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.hall_title, onBack = { navController.popBackStack() }) {
            Text(
                text = stringResource(R.string.hall_total_damage, save.totalDamage),
                color = GameColors.gold,
                fontWeight = FontWeight.Bold
            )
            SectionTitle(stringResource(R.string.hall_top_runs))
            if (save.hallOfFame.isEmpty()) {
                Text(
                    text = stringResource(R.string.hall_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = GameColors.ink
                )
                Text(text = stringResource(R.string.hall_empty_text), color = GameColors.muted)
            } else {
                val sorted = save.hallOfFame.sortedByDescending { it.damage }.take(10)
                for ((index, record) in sorted.withIndex()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        colors = gameCardColors()
                    ) {
                        Row(
                            modifier = Modifier.padding(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = GameColors.gold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = Spacing.sm)
                            )
                            Text(
                                text = stringResource(
                                    R.string.hall_run_item,
                                    record.damage,
                                    stringResource(regionNameRes(record.regionId)),
                                    record.date
                                ),
                                color = GameColors.ink
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
            val bestDaily = vm.bestDaily7Days()
            Text(
                text = if (bestDaily > 0) {
                    stringResource(R.string.hall_best_daily, bestDaily)
                } else {
                    stringResource(R.string.hall_best_daily_none)
                },
                color = GameColors.ink
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            SectionTitle(stringResource(R.string.hall_weekly))
            val weekly = save.weeklyTournament
            if (weekly.weekId == vm.currentWeekId() && weekly.bestDamage > 0) {
                Text(text = stringResource(R.string.hall_weekly_best, weekly.bestDamage), color = GameColors.gold)
                Text(text = stringResource(R.string.hall_weekly_yours, weekly.bestDamage), color = GameColors.ink)
            } else {
                Text(text = stringResource(R.string.hall_weekly_none), color = GameColors.muted)
            }
        }
    }
}

// ---- Settings ----

/**
 * Full settings screen: music, sfx, haptics, camera shake, effects
 * quality, language (applied by recreating the activity so the
 * attachBaseContext override picks the stored locale) and save reset.
 */
@Composable
fun SettingsScreen(vm: GameViewModel, navController: NavController) {
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    vm.resetSave()
                    navController.popBackStack("camp", false)
                }) { Text(stringResource(R.string.settings_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    FullscreenBackground(R.drawable.bg_camp) {
        ScreenColumn(R.string.settings_title, onBack = { navController.popBackStack() }) {
            SettingSwitch(
                titleRes = R.string.settings_music,
                descRes = R.string.settings_music_desc,
                checked = settings.musicEnabled,
                onChange = { vm.setMusic(it) }
            )
            SettingSwitch(
                titleRes = R.string.settings_sfx,
                descRes = R.string.settings_sfx_desc,
                checked = settings.sfxEnabled,
                onChange = { vm.setSfx(it) }
            )
            SettingSwitch(
                titleRes = R.string.settings_haptics,
                descRes = R.string.settings_haptics_desc,
                checked = settings.hapticsEnabled,
                onChange = { vm.setHapticsSetting(it) }
            )
            SettingSwitch(
                titleRes = R.string.settings_camera_shake,
                descRes = R.string.settings_camera_shake_desc,
                checked = settings.cameraShakeEnabled,
                onChange = { vm.setCameraShake(it) }
            )

            SectionTitle(stringResource(R.string.settings_effects_quality))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ActionButton(
                    label = stringResource(R.string.settings_effects_quality_low),
                    primary = settings.effectsQuality == EffectsQuality.LOW,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setEffectsQuality(EffectsQuality.LOW) }
                )
                ActionButton(
                    label = stringResource(R.string.settings_effects_quality_medium),
                    primary = settings.effectsQuality == EffectsQuality.MEDIUM,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setEffectsQuality(EffectsQuality.MEDIUM) }
                )
                ActionButton(
                    label = stringResource(R.string.settings_effects_quality_high),
                    primary = settings.effectsQuality == EffectsQuality.HIGH,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setEffectsQuality(EffectsQuality.HIGH) }
                )
            }

            SectionTitle(stringResource(R.string.settings_language))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ActionButton(
                    label = stringResource(R.string.settings_language_system),
                    primary = settings.language == AppLanguage.SYSTEM,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.setLanguage(AppLanguage.SYSTEM)
                        (context as? ComponentActivity)?.recreate()
                    }
                )
                ActionButton(
                    label = stringResource(R.string.settings_language_ru),
                    primary = settings.language == AppLanguage.RU,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.setLanguage(AppLanguage.RU)
                        (context as? ComponentActivity)?.recreate()
                    }
                )
                ActionButton(
                    label = stringResource(R.string.settings_language_en),
                    primary = settings.language == AppLanguage.EN,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.setLanguage(AppLanguage.EN)
                        (context as? ComponentActivity)?.recreate()
                    }
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xl))
            Text(text = stringResource(R.string.settings_reset), color = GameColors.ink)
            Text(
                text = stringResource(R.string.settings_reset_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = GameColors.muted
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            ActionButton(
                label = stringResource(R.string.settings_reset),
                modifier = Modifier.fillMaxWidth(),
                onClick = { showResetDialog = true }
            )
        }
    }
}

@Composable
private fun SettingSwitch(
    titleRes: Int,
    descRes: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(titleRes), color = GameColors.ink)
            Text(
                text = stringResource(descRes),
                style = MaterialTheme.typography.bodyMedium,
                color = GameColors.muted
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ---- Incompatible save ----

@Composable
fun IncompatibleSaveScreen(vm: GameViewModel) {
    FullscreenBackground(R.drawable.bg_camp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(Spacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.incompatible_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = GameColors.ink
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(text = stringResource(R.string.incompatible_text), color = GameColors.muted)
            Spacer(modifier = Modifier.height(Spacing.xl))
            ActionButton(
                label = stringResource(R.string.incompatible_start_new),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { vm.resetCorruptedSave() }
            )
        }
    }
}