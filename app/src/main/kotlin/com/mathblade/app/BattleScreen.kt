package com.mathblade.app
import com.mathblade.R

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mathblade.core.AnswerMode
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Equipment
import com.mathblade.core.MathProblem
import com.mathblade.core.Operation
import com.mathblade.core.traceFor
import kotlinx.coroutines.delay

private val Ink = Color(0xFF1A1420)
private val Paper = Color(0xFFF2EAD8)
private val Gold = Color(0xFFE6B84A)
private val Muted = GameColors.muted

/** Damage at or above this value lands with the big stamp on the stage. */
private const val BIG_HIT_THRESHOLD = 45

@Composable
fun AnswerFields(
    problem: MathProblem,
    onSubmit: (String?, String?, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var answer by remember(problem) { mutableStateOf("") }
    var quotient by remember(problem) { mutableStateOf("") }
    var remainder by remember(problem) { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Paper,
        unfocusedTextColor = Paper,
        focusedLabelColor = Muted,
        unfocusedLabelColor = Muted,
        cursorColor = Gold,
        focusedBorderColor = Gold,
        unfocusedBorderColor = Muted
    )
    Column(modifier = modifier) {
        if (problem.operation == Operation.REMAINDER) {
            Text(
                text = stringResource(R.string.problem_remainder_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = quotient,
                    onValueChange = { quotient = it },
                    label = { Text(stringResource(R.string.battle_quotient_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = remainder,
                    onValueChange = { remainder = it },
                    label = { Text(stringResource(R.string.battle_remainder_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            OutlinedTextField(
                value = answer,
                onValueChange = { answer = it },
                label = { Text(stringResource(R.string.battle_answer_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                if (problem.operation == Operation.REMAINDER) {
                    onSubmit(null, quotient, remainder)
                } else {
                    onSubmit(answer, null, null)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.battle_answer_button))
        }
    }
}

/** Animated badge showing how the player answers this strike. */
@Composable
fun StrikeModeBadge(mode: AnswerMode, modifier: Modifier = Modifier) {
    val (label, color) = when (mode) {
        AnswerMode.NUMPAD -> stringResource(R.string.battle_answer_mode_numpad) to Gold
        AnswerMode.CHOICE -> stringResource(R.string.battle_answer_mode_choice) to Color(0xFF8FD18A)
        AnswerMode.STEP -> stringResource(R.string.battle_answer_mode_step) to Color(0xFFC4A0FF)
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "badge"
    )
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(text = label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Answer panel for all input modes. NUMPAD keeps the classic numeric entry,
 * CHOICE offers tap-to-pick options, STEP asks for a concrete intermediate
 * value from the reasoning trace. Every path funnels into the same strike.
 */
@Composable
fun AnswerPanel(
    mode: AnswerMode,
    problem: MathProblem,
    options: List<com.mathblade.core.ChoiceOption>,
    steps: List<com.mathblade.core.ReasoningStep>,
    targetStepIndex: Int,
    enabled: Boolean,
    onSubmitText: (String?, String?, String?) -> Unit,
    onSubmitValue: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when (mode) {
        AnswerMode.NUMPAD -> AnswerFields(
            problem = problem,
            onSubmit = onSubmitText,
            modifier = modifier
        )
        AnswerMode.CHOICE -> {
            val visible = options.take(4)
            Column(modifier = modifier) {
                Text(
                    text = stringResource(R.string.answer_choice_hint),
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                visible.forEach { option ->
                    Button(
                        onClick = { onSubmitValue(option.value) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Text(option.value.toString(), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        AnswerMode.STEP -> {
            var stepAnswer by remember(problem) { mutableStateOf("") }
            val step = steps.getOrNull(targetStepIndex)
            Column(modifier = modifier) {
                if (step != null) {
                    Text(
                        text = stringResource(R.string.answer_step_hint),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = step.expression,
                        color = Gold,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = stepAnswer,
                    onValueChange = { stepAnswer = it },
                    label = { Text(stringResource(R.string.answer_step_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Paper,
                        unfocusedTextColor = Paper,
                        focusedLabelColor = Muted,
                        unfocusedLabelColor = Muted,
                        cursorColor = Gold,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Muted
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        stepAnswer.trim().toIntOrNull()?.let(onSubmitValue)
                    },
                    enabled = enabled && stepAnswer.trim().toIntOrNull() != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.battle_answer_button)) }
            }
        }
    }
}

/**
 * Battle screen with juice: camera shake on hits, gold/red hit flashes,
 * a particle pool over the stage, floating damage numbers, a big stamped
 * damage number on heavy hits (visual hit stop), a monster entrance
 * animation, a boss hp bar with the 60% / 30% phase markers, a "+1
 * heart" banner on boss phases, a combo badge for hot streaks, and a
 * pause overlay. Effects respect the player's settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BattleScreen(vm: GameViewModel, navController: NavController, regionId: Int) {
    val snapshot by vm.battle.collectAsState()
    val runResult by vm.runResult.collectAsState()
    val save by vm.save.collectAsState()
    val settings by vm.settings.collectAsState()
    var showExitDialog by remember { mutableStateOf(false) }
    var showPaused by remember { mutableStateOf(false) }

    val shake = rememberCameraShake(enabled = settings.cameraShakeEnabled)
    val particles = rememberParticleSystem(settings.effectsQuality)
    val palette = listOf(Color(0xFFFFD66B), Color(0xFFE6B84A), Color(0xFFF2EAD8))
    val floating = remember { mutableStateListOf<FloatingDamageItem>() }
    val floatId = remember { mutableIntStateOf(0) }
    val flashGold = remember { mutableIntStateOf(0) }
    val flashRed = remember { mutableIntStateOf(0) }
    val burstTick = remember { mutableIntStateOf(0) }
    val bigHitTrigger = remember { mutableIntStateOf(0) }
    var bigHitDamage by remember { mutableStateOf(0) }
    // Spаwn animation keyed by the monster slot: replays on each new foe.
    val spawnAnim = remember { Animatable(1f) }
    var lastMonsterKey by remember { mutableStateOf("") }

    LaunchedEffect(runResult) {
        when (runResult) {
            is RunResult.Death -> navController.navigate("death") {
                popUpTo("camp") { inclusive = false }
            }
            is RunResult.Victory -> navController.navigate("victory") {
                popUpTo("camp") { inclusive = false }
            }
            null -> Unit
        }
    }

    BackHandler(enabled = snapshot != null) { showExitDialog = true }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text(stringResource(R.string.battle_exit_title)) },
            text = { Text(stringResource(R.string.battle_exit_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    vm.leaveBattle()
                    navController.popBackStack("camp", false)
                }) { Text(stringResource(R.string.battle_exit_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text(stringResource(R.string.battle_exit_stay))
                }
            }
        )
    }

    val snap = snapshot
    if (snap == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.common_loading), color = Paper)
        }
        return
    }

    val displayAnimation = if (snap.feedback == null) CombatAnimationState.IDLE else snap.animation
    val context = LocalContext.current

    // Monster entrance: scale + fade in when the foe changes.
    val monsterKey = snap.monster.id + "#" + snap.monsterIndex
    LaunchedEffect(monsterKey) {
        if (monsterKey != lastMonsterKey) {
            lastMonsterKey = monsterKey
            spawnAnim.snapTo(0f)
            spawnAnim.animateTo(1f, tween(220))
        }
    }

    LaunchedEffect(snap.feedback) {
        when (val fb = snap.feedback) {
            is BattleFeedback.Correct -> {
                flashGold.intValue++
                burstTick.intValue++
                floating += FloatingDamageItem(floatId.intValue++, "-" + fb.breakdown.total)
                if (floating.size > FloatingDamagePool.MAX_ITEMS) {
                    floating.removeAt(0)
                }
                shake.shake(strengthDp = 6f)
                if (fb.breakdown.total >= BIG_HIT_THRESHOLD) {
                    bigHitDamage = fb.breakdown.total
                    bigHitTrigger.intValue++
                }
            }
            is BattleFeedback.Wrong -> {
                flashRed.intValue++
                shake.shake(strengthDp = 10f)
            }
            null -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .imePadding()
            .navigationBarsPadding()
            .statusBarsPadding()
            .cameraShake(shake)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Ink.copy(alpha = 0.82f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(monsterNameRes(snap.monster.id)),
                            color = Paper,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (snap.isBoss) {
                            Text(
                                text = stringResource(R.string.monster_boss_label) +
                                    " · " + stringResource(R.string.battle_boss_phase, snap.phase),
                                color = Gold
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.battle_monster_counter,
                                snap.monsterIndex + 1,
                                snap.monsterTotal
                            ),
                            color = Muted
                        )
                    }
                    if (save.currentStreak >= 2) {
                        Text(
                            text = stringResource(R.string.arena_combo, save.currentStreak),
                            color = Gold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    OutlinedButton(onClick = { showPaused = true }) {
                        Text(stringResource(R.string.battle_pause), color = Gold)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (snap.isBoss) {
                    BossHpBar(current = snap.monsterHp, max = snap.monsterMaxHp)
                } else {
                    HpBar(current = snap.monsterHp, max = snap.monsterMaxHp)
                }
                HeartsRow(lives = snap.lives, maxLives = snap.maxLives)
                if (snap.phaseBannerPhase != null) {
                    Text(
                        text = stringResource(R.string.battle_phase_changed) +
                            " " + stringResource(R.string.battle_boss_phase, snap.phaseBannerPhase),
                        color = Gold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val v = spawnAnim.value
                            alpha = 0.6f + 0.4f * v
                            scaleX = 0.92f + 0.08f * v
                            scaleY = 0.92f + 0.08f * v
                        }
                ) {
                    VectorBattleStage(
                        regionId = regionId,
                        monsterId = snap.monster.id,
                        operation = snap.strikeOperation,
                        armorId = save.armorId,
                        swordId = save.equippedSword,
                        animation = displayAnimation,
                        showHit = snap.feedback is BattleFeedback.Correct,
                        phase = if (snap.isBoss) snap.phase else 1,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                ParticleLayer(
                    system = particles,
                    burstTrigger = burstTick.intValue,
                    burstCenter = Offset(0.74f, 0.62f),
                    burstCount = particleBurstCount(settings.effectsQuality),
                    palette = palette,
                    modifier = Modifier.matchParentSize()
                )
                ImpactFlash(
                    trigger = snap.feedbackEpoch,
                    color = Color(0xFFFFD66B),
                    modifier = Modifier.matchParentSize()
                )
                for (index in floating.indices) {
                    val item = floating[index]
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(
                                x = 120.dp + 18.dp * ((index % 3) - 1),
                                y = (-40).dp + 26.dp * (index / 3)
                            )
                    ) {
                        FloatingDamageText(
                            item = item,
                            onDone = { floating.remove(item) },
                            modifier = Modifier
                        )
                    }
                }
                BigHitStamp(trigger = bigHitTrigger.intValue, damage = bigHitDamage)
                HitStopOverlay(
                    trigger = snap.feedbackEpoch,
                    durationMs = snap.hitStopMs,
                    modifier = Modifier.matchParentSize()
                )
                PhaseLifeBanner(phaseBanner = snap.phaseBannerPhase)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .background(Ink.copy(alpha = 0.92f))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                val problem = snap.problem
                if (snap.fallen != null) {
                    Text(
                        text = stringResource(
                            R.string.battle_fallen_title,
                            stringResource(monsterNameRes(snap.fallen.monsterId))
                        ),
                        color = Paper,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            R.string.battle_fallen_reward,
                            snap.fallen.gold,
                            snap.fallen.xp
                        ),
                        color = Gold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { vm.continueAfterFallen() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.battle_next_monster)) }
                } else if (problem == null) {
                    if (snap.isBoss && snap.phase == 1) {
                        Text(
                            text = stringResource(bossIntroRes(snap.regionId)),
                            color = Gold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(stringResource(R.string.strike_hint), color = Muted)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.strike_power), color = Paper, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StrikeChip(
                            label = stringResource(R.string.strike_easy),
                            selected = snap.strikeDifficulty == com.mathblade.core.Difficulty.EASY,
                            onClick = { vm.selectStrike(com.mathblade.core.Difficulty.EASY, snap.strikeOperation) },
                            modifier = Modifier.weight(1f)
                        )
                        StrikeChip(
                            label = stringResource(R.string.strike_medium),
                            selected = snap.strikeDifficulty == com.mathblade.core.Difficulty.MEDIUM,
                            onClick = { vm.selectStrike(com.mathblade.core.Difficulty.MEDIUM, snap.strikeOperation) },
                            modifier = Modifier.weight(1f)
                        )
                        StrikeChip(
                            label = stringResource(R.string.strike_hard),
                            selected = snap.strikeDifficulty == com.mathblade.core.Difficulty.HARD,
                            onClick = { vm.selectStrike(com.mathblade.core.Difficulty.HARD, snap.strikeOperation) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val sword = Equipment.swordById(save.equippedSword)
                    val swordRate = sword?.effectiveMultiplier(save.forgeLevels[save.equippedSword] ?: 0) ?: 1.0
                    val schoolRate = snap.strikeOperation.damageCoefficient()
                    val streakRate = com.mathblade.core.StreakBonus.bonus(save.currentStreak)
                    val approx = kotlin.math.round(
                        snap.strikeDifficulty.baseDamage * schoolRate * swordRate * streakRate
                    ).toInt().coerceAtLeast(1)
                    Text(
                        text = stringResource(
                            R.string.strike_preview,
                            snap.strikeDifficulty.baseDamage,
                            rateText(schoolRate),
                            rateText(swordRate),
                            approx
                        ),
                        color = Gold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.strike_school), color = Paper, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.mathblade.core.Operation.entries.forEach { op ->
                            StrikeChip(
                                label = stringResource(operationNameRes(op)),
                                selected = snap.strikeOperation == op,
                                onClick = { vm.selectStrike(snap.strikeDifficulty, op) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { vm.launchStrike() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.strike_launch)) }
                } else {
                    val trace = remember(problem) { traceFor(problem) }
                    val problemText = remember(problem) { formatProblem(context, problem) }
                    Text(
                        text = problemText,
                        color = Paper,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.battle_school_label,
                                stringResource(operationNameRes(problem.operation))
                            ),
                            color = Muted
                        )
                        StrikeModeBadge(snap.answerMode)
                    }
                    if (snap.feedback == null) {
                        CompactMathHint(trace = trace, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        AnswerPanel(
                            mode = snap.answerMode,
                            problem = problem,
                            options = snap.answerOptions,
                            steps = trace.steps,
                            targetStepIndex = snap.targetStepIndex,
                            enabled = true,
                            onSubmitText = { a, q, r -> vm.submitBattleAnswer(a, q, r) },
                            onSubmitValue = { value -> vm.submitAlternativeAnswer(value) }
                        )
                        TextButton(onClick = { vm.cancelStrike() }) {
                            Text(stringResource(R.string.strike_change), color = Gold)
                        }
                    }
                    when (val fb = snap.feedback) {
                        is BattleFeedback.Correct -> {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.battle_correct) + " -" + fb.breakdown.total,
                                color = Gold,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(text = fb.breakdown.breakdownText, color = Paper)
                        }
                        is BattleFeedback.Wrong -> {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.battle_wrong),
                                color = Color(0xFFE07060),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        null -> Unit
                    }
                    if (snap.feedback != null) {
                        MathVisualCard(
                            trace = trace,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            showHint = false
                        )
                    }
                    if (Equipment.amuletRevealsLastDigit(save.amuletId)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        if (snap.hintDigit != null) {
                            Text(stringResource(R.string.battle_hint_text, snap.hintDigit), color = Gold)
                        } else if (!snap.hintUsed) {
                            OutlinedButton(
                                onClick = { vm.useHint() },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.battle_hint_button)) }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showExitDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.common_to_camp)) }
            }
        }

        FlashOverlay(
            trigger = flashGold.intValue,
            strength = 0.26f,
            durationMs = 220,
            color = Color(0xFFFFE9B0)
        )
        FlashOverlay(
            trigger = flashRed.intValue,
            strength = 0.30f,
            durationMs = 260,
            color = Color(0xFFB03020)
        )

        if (showPaused) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xF212100C))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { }
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.battle_paused_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Paper,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showPaused = false },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.battle_resume)) }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            showPaused = false
                            vm.leaveBattle()
                            navController.popBackStack("camp", false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.common_to_camp)) }
                }
            }
        }
    }
}

/**
 * Boss hp bar with the phase threshold markers: the boss changes school
 * when hp drops to 60% and 30% of max, so both values are drawn as gold
 * ticks on the bar.
 */
@Composable
private fun BossHpBar(current: Int, max: Int, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = Color(0xFF3A3226),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        val frac = if (max > 0) (current.toFloat() / max) else 0f
        drawRoundRect(
            color = Color(0xFFC0392B),
            size = Size(w * frac.coerceIn(0f, 1f), h),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        val marker60 = w * 0.6f
        val marker30 = w * 0.3f
        drawLine(
            color = Gold,
            start = Offset(marker60, 0f),
            end = Offset(marker60, h),
            strokeWidth = 3f
        )
        drawLine(
            color = Gold,
            start = Offset(marker30, 0f),
            end = Offset(marker30, h),
            strokeWidth = 3f
        )
    }
}

/** Heavy-hit stamp: the damage number slams onto the stage, 1.7 to 1.0 scale. */
@Composable
private fun BigHitStamp(trigger: Int, damage: Int) {
    var visible by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            visible = true
            scale.snapTo(1.7f)
            scale.animateTo(1f, tween(140))
            delay(500)
            visible = false
        }
    }
    if (!visible) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "-" + damage,
            color = Color(0xFFFFE9B0),
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
        )
    }
}

/** "+1 heart" banner shown when a boss phase fires; fades itself out. */
@Composable
private fun PhaseLifeBanner(phaseBanner: Int?) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(phaseBanner) {
        if (phaseBanner != null) {
            visible = true
            delay(1100)
            visible = false
        } else {
            visible = false
        }
    }
    if (!visible || phaseBanner == null) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(top = 84.dp)
                .background(Color(0xCC1E1A14), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.battle_phase_changed) +
                    " " + stringResource(R.string.battle_boss_phase, phaseBanner),
                color = Gold,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = "+1 " + stringResource(R.string.heart_symbol),
                color = Color(0xFFC0392B),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

private fun rateText(value: Double): String {
    val rounded = kotlin.math.round(value * 100.0) / 100.0
    val text = rounded.toString()
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

@Composable
private fun StrikeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = if (selected) Gold else Color(0xFF2A241C),
            contentColor = if (selected) Ink else Paper
        )
    ) {
        Text(label)
    }
}

@Composable
fun DeathScreen(vm: GameViewModel, navController: NavController) {
    val result = (vm.runResult.collectAsState().value as? RunResult.Death)
    FullscreenBackground(R.drawable.bg_camp) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.death_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = stringResource(R.string.death_text))
            if (result != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = stringResource(R.string.death_run_damage, result.runDamage))
                Text(text = stringResource(R.string.battle_fallen_reward, result.runGold, result.runXp))
            }
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { navController.popBackStack("camp", false) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.common_to_camp)) }
        }
    }
}

@Composable
fun VictoryScreen(vm: GameViewModel, navController: NavController) {
    val result = (vm.runResult.collectAsState().value as? RunResult.Victory)
    val stars = vm.lastRunStars.collectAsState().value
    FullscreenBackground(R.drawable.bg_camp) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.victory_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = stringResource(R.string.victory_text))
            if (result != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = stringResource(bossOutroRes(result.regionId)), color = GameColors.muted)
                Spacer(modifier = Modifier.height(8.dp))
                if (stars != null) {
                    Text(
                        text = buildString {
                            repeat(stars) { append("★") }
                            repeat(3 - stars) { append("☆") }
                        },
                        fontSize = 34.sp,
                        color = Gold,
                        fontWeight = FontWeight.Bold
                    )
                    if (stars == 3) {
                        Text(
                            text = stringResource(R.string.victory_perfect),
                            color = Gold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(text = stringResource(R.string.victory_reward, result.runGold, result.runXp))
                Text(text = stringResource(R.string.victory_run_damage, result.runDamage))
                Spacer(modifier = Modifier.height(8.dp))
                if (result.nextRegionId != null) {
                    Text(
                        text = stringResource(
                            R.string.victory_region_unlocked,
                            stringResource(regionNameRes(result.nextRegionId))
                        )
                    )
                } else {
                    Text(text = stringResource(R.string.victory_last_region))
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { navController.popBackStack("camp", false) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.common_to_camp)) }
        }
    }
}
