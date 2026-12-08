package com.mathblade.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mathblade.R
import com.mathblade.core.AnswerMode
import com.mathblade.core.ChoiceOption
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Difficulty
import com.mathblade.core.EnemyIntent
import com.mathblade.core.Equipment
import com.mathblade.core.HeatLevel
import com.mathblade.core.MathProblem
import com.mathblade.core.Operation
import com.mathblade.core.ReasoningStep
import com.mathblade.core.SaveData
import com.mathblade.core.StreakBonus
import com.mathblade.core.StrikeAction
import com.mathblade.core.traceFor
import kotlinx.coroutines.delay

/** Урон начиная с этого значения бьёт большой печатью по сцене. */
private const val BIG_HIT_THRESHOLD = 45

/** Максимум символов в одном поле ответа: длиннее школьный пример не бывает. */
private const val MAX_ANSWER_LENGTH = 6

private fun rateText(value: Double): String {
    val rounded = kotlin.math.round(value * 100.0) / 100.0
    val text = rounded.toString()
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

/** Подпись телеграфа врага. */
private fun intentLabelRes(intent: EnemyIntent): Int = when (intent) {
    EnemyIntent.NORMAL -> R.string.battle_intent_normal
    EnemyIntent.HEAVY -> R.string.battle_intent_heavy
    EnemyIntent.GUARDED -> R.string.battle_intent_guarded
    EnemyIntent.FINISH -> R.string.battle_intent_finish
}

private fun intentAccent(intent: EnemyIntent): Color = when (intent) {
    EnemyIntent.NORMAL -> HudGold
    EnemyIntent.HEAVY -> HudRed
    EnemyIntent.GUARDED -> HudBlue
    EnemyIntent.FINISH -> HudGreen
}

/** Подпись текущего темпа ответов. */
private fun heatLabelRes(heat: HeatLevel): Int = when (heat) {
    HeatLevel.NONE -> R.string.battle_heat_none
    HeatLevel.WARM -> R.string.battle_heat_warm
    HeatLevel.CRITICAL -> R.string.battle_heat_critical
    HeatLevel.OVERHEAT -> R.string.battle_heat_overheat
}

private fun heatAccent(heat: HeatLevel): Color = when (heat) {
    HeatLevel.NONE -> HudMuted
    HeatLevel.WARM -> HudGold
    HeatLevel.CRITICAL -> HudGreen
    HeatLevel.OVERHEAT -> HudRed
}

private fun actionLabelRes(action: StrikeAction): Int = when (action) {
    StrikeAction.STRIKE -> R.string.battle_action_strike
    StrikeAction.GUARD -> R.string.battle_action_guard
    StrikeAction.FINISHER -> R.string.battle_action_finisher
}

/** Короткое объяснение эффекта действия: игрок не должен угадывать правила. */
private fun actionHintRes(action: StrikeAction): Int = when (action) {
    StrikeAction.STRIKE -> R.string.battle_action_strike_hint
    StrikeAction.GUARD -> R.string.battle_action_guard_hint
    StrikeAction.FINISHER -> R.string.battle_action_finisher_hint
}

/**
 * Панель ввода ответа: цифровая панель, выбор варианта или промежуточный
 * шаг. Все пути ведут в один удар, поэтому вызывающий код не различает
 * режимы. Компонент общий для боя, кузницы и челленджа дня.
 */
@Composable
fun AnswerPanel(
    mode: AnswerMode,
    problem: MathProblem,
    options: List<ChoiceOption>,
    steps: List<ReasoningStep>,
    targetStepIndex: Int,
    enabled: Boolean,
    onSubmitText: (String?, String?, String?) -> Unit,
    onSubmitValue: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    when (mode) {
        AnswerMode.NUMPAD -> {
            val isRemainder = problem.operation == Operation.REMAINDER
            var main by remember(problem) { mutableStateOf("") }
            var quotient by remember(problem) { mutableStateOf("") }
            var remainder by remember(problem) { mutableStateOf("") }
            var active by remember(problem) { mutableIntStateOf(0) }

            fun appendDigit(digit: Char) {
                if (isRemainder && active == 1) {
                    if (remainder.length < MAX_ANSWER_LENGTH) remainder += digit
                } else if (isRemainder) {
                    if (quotient.length < MAX_ANSWER_LENGTH) quotient += digit
                } else {
                    if (main.length < MAX_ANSWER_LENGTH) main += digit
                }
            }

            fun backspace() {
                if (isRemainder && active == 1) {
                    if (remainder.isNotEmpty()) remainder = remainder.dropLast(1)
                } else if (isRemainder) {
                    if (quotient.isNotEmpty()) quotient = quotient.dropLast(1)
                } else if (main.isNotEmpty()) {
                    main = main.dropLast(1)
                }
            }

            fun clearActive() {
                if (isRemainder && active == 1) {
                    remainder = ""
                } else if (isRemainder) {
                    quotient = ""
                } else {
                    main = ""
                }
            }

            val canSubmit = if (isRemainder) {
                quotient.isNotEmpty() && remainder.isNotEmpty()
            } else {
                main.isNotEmpty()
            }

            Column(modifier = modifier.fillMaxWidth()) {
                if (isRemainder) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnswerDisplay(
                            value = quotient,
                            label = stringResource(R.string.battle_quotient_label),
                            active = active == 0,
                            modifier = Modifier.weight(1f),
                            onClick = { active = 0 }
                        )
                        AnswerDisplay(
                            value = remainder,
                            label = stringResource(R.string.battle_remainder_label),
                            active = active == 1,
                            modifier = Modifier.weight(1f),
                            onClick = { active = 1 }
                        )
                    }
                } else {
                    AnswerDisplay(
                        value = main,
                        label = stringResource(R.string.battle_answer_label),
                        active = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                NumericKeypad(
                    enabled = enabled,
                    onDigit = ::appendDigit,
                    onBackspace = ::backspace,
                    onClear = ::clearActive
                )
                Spacer(modifier = Modifier.height(7.dp))
                ActionButton(
                    label = stringResource(R.string.battle_answer_button),
                    enabled = enabled && canSubmit,
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (isRemainder) {
                            onSubmitText(null, quotient, remainder)
                        } else {
                            onSubmitText(main, null, null)
                        }
                    }
                )
            }
        }

        AnswerMode.CHOICE -> {
            val visible = options.take(4)
            Column(modifier = modifier.fillMaxWidth()) {
                visible.forEach { option ->
                    ChoiceButton(
                        value = option.value.toString(),
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        onClick = { onSubmitValue(option.value) }
                    )
                }
            }
        }

        AnswerMode.STEP -> {
            var entered by remember(problem) { mutableStateOf("") }
            val step = steps.getOrNull(targetStepIndex)
            Column(modifier = modifier.fillMaxWidth()) {
                if (step != null) {
                    Text(
                        text = step.expression,
                        color = HudGold,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                AnswerDisplay(
                    value = entered,
                    label = stringResource(R.string.answer_step_label),
                    active = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                NumericKeypad(
                    enabled = enabled,
                    onDigit = { digit ->
                        if (entered.length < MAX_ANSWER_LENGTH) entered += digit
                    },
                    onBackspace = { if (entered.isNotEmpty()) entered = entered.dropLast(1) },
                    onClear = { entered = "" }
                )
                Spacer(modifier = Modifier.height(7.dp))
                ActionButton(
                    label = stringResource(R.string.battle_answer_button),
                    enabled = enabled && entered.isNotEmpty(),
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        entered.trim().toIntOrNull()?.let(onSubmitValue)
                    }
                )
            }
        }
    }
}

/** Совместимость: старый вызов с тремя полями ввода. */
@Composable
fun AnswerFields(
    problem: MathProblem,
    onSubmit: (String?, String?, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    AnswerPanel(
        mode = AnswerMode.NUMPAD,
        problem = problem,
        options = emptyList(),
        steps = emptyList(),
        targetStepIndex = -1,
        enabled = true,
        onSubmitText = onSubmit,
        onSubmitValue = { },
        modifier = modifier
    )
}

/** Плашка режима ответа: подсказывает, чего ждёт текущий удар. */
@Composable
fun StrikeModeBadge(mode: AnswerMode, modifier: Modifier = Modifier) {
    val (label, color) = when (mode) {
        AnswerMode.NUMPAD -> stringResource(R.string.battle_answer_mode_numpad) to HudGold
        AnswerMode.CHOICE -> stringResource(R.string.battle_answer_mode_choice) to HudGreen
        AnswerMode.STEP -> stringResource(R.string.battle_answer_mode_step) to HudBlue
    }
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text = label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Экран боя.
 *
 * Компоновка — три слоя, а не три полосы:
 *  0. сцена на весь экран (герой слева, монстр справа);
 *  1. компактная карточка врага сверху: имя, здоровье, сердца, телеграф,
 *     темп. Она плавает над сценой, а не отрезает её;
 *  2. карточка решения снизу: действие, сила, школа и ввод ответа.
 *
 * Между ними сцена видна целиком, поэтому удар героя, полёт частиц и
 * цифры урона читаются, а не сжаты в узкую щель.
 */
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
    val palette = remember { listOf(Color(0xFFFFD66B), Color(0xFFE6B84A), Color(0xFFF2EAD8)) }
    val floating = remember { mutableStateListOf<FloatingDamageItem>() }
    val floatId = remember { mutableIntStateOf(0) }
    val flashGold = remember { mutableIntStateOf(0) }
    val flashRed = remember { mutableIntStateOf(0) }
    val flashBlock = remember { mutableIntStateOf(0) }
    val burstTick = remember { mutableIntStateOf(0) }
    val bigHitTrigger = remember { mutableIntStateOf(0) }
    var bigHitDamage by remember { mutableStateOf(0) }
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
            Text(stringResource(R.string.common_loading), color = HudCream)
        }
        return
    }

    val displayAnimation = if (snap.feedback == null) CombatAnimationState.IDLE else snap.animation
    val context = LocalContext.current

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
                if (fb.breakdown.total == 0) {
                    flashBlock.intValue++
                    shake.shake(strengthDp = 3f)
                } else {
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
            .background(HudInk)
            .cameraShake(shake)
    ) {
        // --- слой 0: сцена на весь экран ---
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val v = spawnAnim.value
                    alpha = 0.55f + 0.45f * v
                    scaleX = 0.96f + 0.04f * v
                    scaleY = 0.96f + 0.04f * v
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

        // мягкие скримы сверху и снизу: сцена не спорит с панелями
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        HudInk.copy(alpha = 0.75f),
                        Color.Transparent,
                        Color.Transparent,
                        HudInk.copy(alpha = 0.80f)
                    ),
                    startY = 0f,
                    endY = size.height
                )
            )
        }

        ParticleLayer(
            system = particles,
            burstTrigger = burstTick.intValue,
            burstCenter = Offset(0.72f, 0.46f),
            burstCount = particleBurstCount(settings.effectsQuality),
            palette = palette,
            modifier = Modifier.fillMaxSize()
        )
        ImpactFlash(
            trigger = snap.feedbackEpoch,
            color = Color(0xFFFFD66B),
            modifier = Modifier.fillMaxSize()
        )
        ImpactFlash(
            trigger = flashBlock.intValue,
            color = HudBlue,
            modifier = Modifier.fillMaxSize()
        )
        for (item in floating) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(start = 60.dp, bottom = 40.dp)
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
            modifier = Modifier.fillMaxSize()
        )
        if (snap.phaseBannerPhase != null) {
            PhaseBanner(phase = snap.phaseBannerPhase)
        }

        // --- слой 1: карточка врага ---
        EnemyPlate(
            name = stringResource(monsterNameRes(snap.monster.id)),
            isBoss = snap.isBoss,
            phase = snap.phase,
            monsterIndex = snap.monsterIndex,
            monsterTotal = snap.monsterTotal,
            hp = snap.monsterHp,
            maxHp = snap.monsterMaxHp,
            lives = snap.lives,
            maxLives = snap.maxLives,
            streak = save.currentStreak,
            enemyIntent = snap.enemyIntent,
            heat = snap.heat,
            onPause = { showPaused = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )

        // --- слой 2: карточка решения ---
        DecisionDeck(
            snap = snap,
            save = save,
            context = context,
            onSelectStrike = { difficulty, operation -> vm.selectStrike(difficulty, operation) },
            onSelectAction = { action -> vm.selectAction(action) },
            onLaunch = { vm.launchStrike() },
            onCancel = { vm.cancelStrike() },
            onSubmitText = { a, q, r -> vm.submitBattleAnswer(a, q, r) },
            onSubmitValue = { value -> vm.submitAlternativeAnswer(value) },
            onHint = { vm.useHint() },
            onContinue = { vm.continueAfterFallen() },
            onExit = { showExitDialog = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )

        FlashOverlay(
            trigger = flashGold.intValue,
            strength = 0.22f,
            durationMs = 220,
            color = Color(0xFFFFE9B0)
        )
        FlashOverlay(
            trigger = flashRed.intValue,
            strength = 0.28f,
            durationMs = 260,
            color = Color(0xFFB03020)
        )

        if (showPaused) {
            PauseOverlay(
                onResume = { showPaused = false },
                onLeave = {
                    showPaused = false
                    vm.leaveBattle()
                    navController.popBackStack("camp", false)
                }
            )
        }
    }
}

/**
 * Карточка врага: одна строка с именем, вторая — здоровье, третья —
 * сердца и два индикатора (телеграф и темп). Всё компактно, чтобы не
 * закрывать сцену.
 */
@Composable
private fun EnemyPlate(
    name: String,
    isBoss: Boolean,
    phase: Int,
    monsterIndex: Int,
    monsterTotal: Int,
    hp: Int,
    maxHp: Int,
    lives: Int,
    maxLives: Int,
    streak: Int,
    enemyIntent: EnemyIntent,
    heat: HeatLevel,
    onPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingPanel(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = name,
                        color = HudCream,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (isBoss) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.monster_boss_label) + " · " +
                                stringResource(R.string.battle_boss_phase, phase),
                            color = HudGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.battle_monster_counter,
                        monsterIndex + 1,
                        monsterTotal
                    ),
                    color = HudMuted,
                    fontSize = 11.sp
                )
            }
            if (streak >= 2) {
                StatPill(
                    label = stringResource(R.string.arena_combo, streak),
                    value = "x" + rateText(StreakBonus.bonus(streak)),
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            ChipButton(
                label = stringResource(R.string.battle_pause),
                selected = false,
                modifier = Modifier.width(74.dp),
                accent = HudGold,
                onClick = onPause
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        HpTrack(
            current = hp,
            max = maxHp,
            boss = isBoss,
            markers = if (isBoss) listOf(0.6f, 0.3f) else emptyList(),
            showValue = false
        )
        Spacer(modifier = Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeartTrack(lives = lives, maxLives = maxLives)
            Spacer(modifier = Modifier.weight(1f))
            StatPill(
                label = stringResource(R.string.battle_intent_label),
                value = stringResource(intentLabelRes(enemyIntent)),
                accent = intentAccent(enemyIntent)
            )
            Spacer(modifier = Modifier.width(6.dp))
            StatPill(
                label = stringResource(R.string.battle_heat_label),
                value = stringResource(heatLabelRes(heat)),
                accent = heatAccent(heat)
            )
        }
    }
}

/**
 * Карточка решения: замах (действие, сила, школа) или ввод ответа,
 * либо итог павшего врага. Одна панель на все состояния, поэтому экран
 * не «прыгает» между фазами боя.
 */
@Composable
private fun DecisionDeck(
    snap: BattleSnapshot,
    save: SaveData,
    context: android.content.Context,
    onSelectStrike: (Difficulty, Operation) -> Unit,
    onSelectAction: (StrikeAction) -> Unit,
    onLaunch: () -> Unit,
    onCancel: () -> Unit,
    onSubmitText: (String?, String?, String?) -> Unit,
    onSubmitValue: (Int) -> Unit,
    onHint: () -> Unit,
    onContinue: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingPanel(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            val fallen = snap.fallen
            val problem = snap.problem

            when {
                fallen != null -> {
                    Text(
                        text = stringResource(
                            R.string.battle_fallen_title,
                            stringResource(monsterNameRes(fallen.monsterId))
                        ),
                        color = HudCream,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.battle_fallen_reward, fallen.gold, fallen.xp),
                        color = HudGold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ActionButton(
                        label = stringResource(R.string.battle_next_monster),
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onContinue
                    )
                }

                problem == null -> {
                    StrikeSetup(
                        snap = snap,
                        save = save,
                        onSelectStrike = onSelectStrike,
                        onSelectAction = onSelectAction,
                        combo = snap.combo,
                        onLaunch = onLaunch
                    )
                }

                else -> {
                    val trace = remember(problem) { traceFor(problem) }
                    val problemText = remember(problem) { formatProblem(context, problem) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = problemText,
                            color = HudCream,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        StrikeModeBadge(snap.answerMode)
                    }
                    Text(
                        text = stringResource(
                            R.string.battle_school_label,
                            stringResource(operationNameRes(problem.operation))
                        ),
                        color = HudMuted,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (snap.feedback == null) {
                        AnswerPanel(
                            mode = snap.answerMode,
                            problem = problem,
                            options = snap.answerOptions,
                            steps = trace.steps,
                            targetStepIndex = snap.targetStepIndex,
                            enabled = true,
                            onSubmitText = onSubmitText,
                            onSubmitValue = onSubmitValue
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        ActionButton(
                            label = stringResource(R.string.strike_change),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onCancel
                        )
                    } else {
                        when (val fb = snap.feedback) {
                            is BattleFeedback.Correct -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.battle_correct),
                                        color = HudGreen,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (fb.breakdown.total > 0) {
                                        Text(
                                            text = "-" + fb.breakdown.total,
                                            color = HudGold,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.battle_blocked),
                                            color = HudBlue,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (fb.breakdown.total > 0) {
                                    Text(
                                        text = fb.breakdown.breakdownText,
                                        color = HudMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            is BattleFeedback.Wrong -> {
                                Text(
                                    text = stringResource(R.string.battle_wrong),
                                    color = HudRed,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            null -> Unit
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        MathVisualCard(
                            trace = trace,
                            modifier = Modifier.fillMaxWidth(),
                            showHint = false
                        )
                    }

                    if (Equipment.amuletRevealsLastDigit(save.amuletId)) {
                        Spacer(modifier = Modifier.height(6.dp))
                        if (snap.hintDigit != null) {
                            Text(
                                text = stringResource(R.string.battle_hint_text, snap.hintDigit),
                                color = HudGold,
                                fontSize = 12.sp
                            )
                        } else if (!snap.hintUsed) {
                            ActionButton(
                                label = stringResource(R.string.battle_hint_button),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onHint
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            ActionButton(
                label = stringResource(R.string.common_to_camp),
                modifier = Modifier.fillMaxWidth(),
                onClick = onExit
            )
        }
    }
}

/** Замах: действие, сила удара, школа и прогноз урона. */
@Composable
private fun StrikeSetup(
    snap: BattleSnapshot,
    save: SaveData,
    onSelectStrike: (Difficulty, Operation) -> Unit,
    onSelectAction: (StrikeAction) -> Unit,
    combo: Int,
    onLaunch: () -> Unit
) {
    Text(
        text = stringResource(R.string.battle_action_label),
        color = HudCream,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(5.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
        StrikeAction.entries.forEach { candidate ->
            val affordable = candidate != StrikeAction.FINISHER || combo >= 2
            Box(modifier = Modifier.weight(1f)) {
                ChipButton(
                    label = stringResource(actionLabelRes(candidate)),
                    selected = snap.action == candidate,
                    enabled = affordable,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectAction(candidate) }
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = stringResource(actionHintRes(snap.action)),
        color = HudMuted,
        fontSize = 10.sp
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        MeterDots(filled = combo.coerceIn(0, 4), total = 4)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.battle_combo_charges, combo.coerceIn(0, 4)),
            color = if (combo >= 2) HudGold else HudMuted,
            fontSize = 10.sp
        )
    }

    Spacer(modifier = Modifier.height(9.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
        val difficulties = listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
        difficulties.forEach { difficulty ->
            val selected = snap.strikeDifficulty == difficulty
            Box(modifier = Modifier.weight(1f)) {
                ChipButton(
                    label = stringResource(difficultyNameRes(difficulty)),
                    selected = selected,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectStrike(difficulty, snap.strikeOperation) }
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(9.dp))
    Text(
        text = stringResource(R.string.strike_school),
        color = HudCream,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(5.dp))

    val operations = Operation.entries
    var index = 0
    while (index < operations.size) {
        val rowOps = operations.drop(index).take(3)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            rowOps.forEach { op ->
                Box(modifier = Modifier.weight(1f)) {
                    ChipButton(
                        label = stringResource(operationNameRes(op)),
                        selected = snap.strikeOperation == op,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectStrike(snap.strikeDifficulty, op) }
                    )
                }
            }
            repeat(3 - rowOps.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        index += 3
    }

    val sword = Equipment.swordById(save.equippedSword)
    val swordRate = sword?.effectiveMultiplier(save.forgeLevels[save.equippedSword] ?: 0) ?: 1.0
    val schoolRate = snap.strikeOperation.damageCoefficient()
    val streakRate = StreakBonus.bonus(save.currentStreak)
    val heatMultiplier = when (snap.heat) {
        HeatLevel.NONE -> 1.0
        HeatLevel.WARM -> 1.1
        HeatLevel.CRITICAL -> 1.35
        HeatLevel.OVERHEAT -> 0.8
    }
    val actionMultiplier = when (snap.action) {
        StrikeAction.STRIKE -> 1.0
        StrikeAction.GUARD -> 0.0
        StrikeAction.FINISHER -> 1.5
    }
    val approx = kotlin.math.round(
        snap.strikeDifficulty.baseDamage * schoolRate * swordRate * streakRate *
            heatMultiplier * actionMultiplier
    ).toInt()

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        StatPill(
            label = stringResource(R.string.strike_power),
            value = snap.strikeDifficulty.baseDamage.toString(),
            modifier = Modifier.weight(1f)
        )
        StatPill(
            label = stringResource(R.string.strike_school),
            value = rateText(schoolRate),
            modifier = Modifier.weight(1f),
            accent = HudGreen
        )
        StatPill(
            label = stringResource(R.string.strike_weapon),
            value = rateText(swordRate),
            modifier = Modifier.weight(1f),
            accent = HudBlue
        )
        StatPill(
            label = stringResource(R.string.strike_preview, approx),
            value = if (approx > 0) approx.toString() else "—",
            modifier = Modifier.weight(1f),
            accent = HudGold
        )
    }

    if (snap.isBoss && snap.phase == 1) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(bossIntroRes(snap.regionId)),
            color = HudGold,
            fontSize = 12.sp
        )
    }

    Spacer(modifier = Modifier.height(9.dp))
    ActionButton(
        label = stringResource(R.string.strike_launch),
        primary = true,
        modifier = Modifier.fillMaxWidth(),
        onClick = onLaunch
    )
}

/** Оверлей паузы: продолжить или выйти в лагерь. */
@Composable
private fun PauseOverlay(onResume: () -> Unit, onLeave: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF20E0B09))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.battle_paused_title),
                color = HudCream,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(18.dp))
            ActionButton(
                label = stringResource(R.string.battle_resume),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = onResume
            )
            Spacer(modifier = Modifier.height(8.dp))
            ActionButton(
                label = stringResource(R.string.common_to_camp),
                modifier = Modifier.fillMaxWidth(),
                onClick = onLeave
            )
        }
    }
}

/** Печать большого урона: цифра влетает и оседает. */
@Composable
private fun BigHitStamp(trigger: Int, damage: Int) {
    var visible by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            visible = true
            scale.snapTo(1.8f)
            scale.animateTo(1f, tween(140))
            delay(480)
            visible = false
        }
    }
    if (!visible) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "-" + damage,
            color = Color(0xFFFFE9B0),
            fontSize = 46.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
        )
    }
}

/** Баннер смены фазы босса. */
@Composable
private fun PhaseBanner(phase: Int) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(top = 120.dp)
                .background(HudPanel.copy(alpha = 0.92f), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.battle_phase_changed) + " " +
                    stringResource(R.string.battle_boss_phase, phase),
                color = HudGold,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = "+1 " + stringResource(R.string.heart_symbol),
                color = HudRed,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

@Composable
fun DeathScreen(vm: GameViewModel, navController: NavController) {
    val result = (vm.runResult.collectAsState().value as? RunResult.Death)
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
                text = stringResource(R.string.death_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = HudCream
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.death_text),
                color = HudMuted,
                textAlign = TextAlign.Center
            )
            if (result != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = stringResource(R.string.death_run_damage, result.runDamage), color = HudGold)
                Text(
                    text = stringResource(R.string.battle_fallen_reward, result.runGold, result.runXp),
                    color = HudCream
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            ActionButton(
                label = stringResource(R.string.common_to_camp),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { navController.popBackStack("camp", false) }
            )
        }
    }
}

@Composable
fun VictoryScreen(vm: GameViewModel, navController: NavController) {
    val result = (vm.runResult.collectAsState().value as? RunResult.Victory)
    val stars = vm.lastRunStars.collectAsState().value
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
                text = stringResource(R.string.victory_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = HudGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (result != null) {
                Text(
                    text = stringResource(bossOutroRes(result.regionId)),
                    color = HudMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (stars != null) {
                    Text(
                        text = buildString {
                            repeat(stars) { append("★") }
                            repeat(3 - stars) { append("☆") }
                        },
                        fontSize = 34.sp,
                        color = HudGold,
                        fontWeight = FontWeight.Bold
                    )
                    if (stars == 3) {
                        Text(
                            text = stringResource(R.string.victory_perfect),
                            color = HudGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = stringResource(R.string.victory_reward, result.runGold, result.runXp),
                    color = HudCream
                )
                Text(
                    text = stringResource(R.string.victory_run_damage, result.runDamage),
                    color = HudCream
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (result.nextRegionId != null) {
                    Text(
                        text = stringResource(
                            R.string.victory_region_unlocked,
                            stringResource(regionNameRes(result.nextRegionId))
                        ),
                        color = HudGold
                    )
                } else {
                    Text(text = stringResource(R.string.victory_last_region), color = HudCream)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            ActionButton(
                label = stringResource(R.string.common_to_camp),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { navController.popBackStack("camp", false) }
            )
        }
    }
}
