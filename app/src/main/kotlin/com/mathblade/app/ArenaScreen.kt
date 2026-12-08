package com.mathblade.app
import com.mathblade.R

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathblade.core.ArenaBots
import com.mathblade.core.ArenaCatalog
import com.mathblade.core.ArenaLane
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Арена: лобби, матч и конструктор колоды.
 *
 * Цвета берутся из [GameColors] — своих констант здесь нет. Загрузка записи
 * идёт одним путём через [ArenaPrefs]: раньше рядом жил второй, мёртвый
 * загрузчик, который всегда возвращал null, и отдельный Canvas-рендер поля,
 * который никто не вызывал. Оба удалены.
 */

// ================= Лобби =================

@Composable
fun ArenaScreen(vm: GameViewModel, navController: androidx.navigation.NavController) {
    var loadedRecord by remember { mutableStateOf<ArenaRecord?>(null) }
    LaunchedEffect(Unit) {
        val prefs = ArenaPrefs(navController.context)
        prefs.records.collect { loadedRecord = it; return@collect }
    }
    FullscreenBackground(R.drawable.bg_camp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedButton(onClick = { navController.popBackStack() }) {
                Text(stringResource(R.string.common_back))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.arena_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.arena_rating, loadedRecord?.playerRating ?: 1000),
                color = GameColors.gold,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.arena_bots_title))
            val rating = loadedRecord?.playerRating ?: 1000
            for (bot in ArenaBots.bots) {
                val locked = bot.baseRating > rating + 300
                Card5(
                    title = stringResource(botNameRes(bot.id)),
                    subtitle = stringResource(R.string.arena_bot_rating, bot.baseRating),
                    enabled = !locked,
                    lockedText = if (locked) stringResource(R.string.arena_bot_locked) else null,
                    onClick = { navController.navigate("arena_match/${bot.id}") }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { navController.navigate("arena_deck") },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.arena_deck_title)) }

            Spacer(modifier = Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.arena_history_title))
            val history = loadedRecord?.history.orEmpty()
            if (history.isEmpty()) {
                Text(text = stringResource(R.string.arena_history_empty), color = GameColors.dim)
            } else {
                for (entry in history.take(10)) {
                    Text(text = arenaHistoryLine(entry), fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * Строка истории матча. Формат записи: "date;W;+24;caravan".
 * Показываем дату, исход и изменение рейтинга; id соперника не нужен.
 */
private fun arenaHistoryLine(entry: String): String {
    val parts = entry.split(";")
    if (parts.size < 4) return entry
    return "${parts[0]}  ${parts[1]}  ${parts[2]}"
}

/** Names for bots/cards resolve through the localized strings. */
fun botNameRes(botId: String): Int = when (botId) {
    "bot_recruit" -> R.string.arena_bot_recruit
    "bot_apprentice" -> R.string.arena_bot_apprentice
    "bot_caravan" -> R.string.arena_bot_caravan
    "bot_keeper" -> R.string.arena_bot_keeper
    "bot_chronicler" -> R.string.arena_bot_chronicler
    else -> R.string.arena_bot_archchancellor
}

fun arenaCardNameRes(cardId: String): Int = when (cardId) {
    "sprinter" -> R.string.arena_card_sprinter
    "recruit" -> R.string.arena_card_recruit
    "marksman" -> R.string.arena_card_marksman
    "squire" -> R.string.arena_card_squire
    "priest" -> R.string.arena_card_priest
    "bomber" -> R.string.arena_card_bomber
    "archmage" -> R.string.arena_card_archmage
    "barricade" -> R.string.arena_card_barricade
    "fireball" -> R.string.arena_card_fireball
    "frost" -> R.string.arena_card_frost
    "shield" -> R.string.arena_card_shield
    "repair" -> R.string.arena_card_repair
    else -> R.string.arena_card_recruit
}

// ================= Матч =================

@Composable
fun ArenaMatchScreen(vm: GameViewModel, navController: androidx.navigation.NavController, botId: String) {
    val arenaPrefs = remember { ArenaPrefs(navController.context) }
    val deckAndRating by produceState<Pair<List<String>, Int>?>(initialValue = null) {
        val rating = arenaPrefs.currentRating()
        var deck = arenaPrefs.currentDeck()
        if (deck.isEmpty()) deck = ArenaCatalog.DEFAULT_DECK
        value = deck to rating
    }
    val setup = deckAndRating
    if (setup == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.common_loading), color = GameColors.ink)
        }
        return
    }
    val bot = ArenaBots.byId(botId) ?: ArenaBots.bots.first()
    val controller = remember(botId) {
        ArenaMatchController(
            seed = System.currentTimeMillis(),
            botProfileId = botId,
            playerDeck = setup.first,
            playerRating = setup.second,
            botRating = bot.baseRating
        )
    }
    val snapshot by controller.ui.collectAsState()
    var answer by remember { mutableStateOf("") }
    var quotient by remember { mutableStateOf("") }
    var remainder by remember { mutableStateOf("") }
    var selectedLane by remember { mutableStateOf(ArenaLane.TOP) }
    var showResultDone by remember { mutableStateOf(false) }

    LaunchedEffect(controller) {
        while (snapshot.result == null) {
            controller.tick()
            delay(33)
        }
        controller.tick()
    }

    LaunchedEffect(snapshot.result) {
        val result = snapshot.result ?: return@LaunchedEffect
        if (showResultDone) return@LaunchedEffect
        showResultDone = true
        val score = when (result.playerWon) { true -> 1.0; null -> 0.5; false -> 0.0 }
        val delta = com.mathblade.core.ArenaRating.delta(controller.playerRating, controller.botRating, score)
        arenaPrefs.applyResult(
            botId = botId,
            playerWon = result.playerWon,
            ratingDelta = delta,
            dateIso = LocalDate.now().toString()
        )
        vm.addArenaResult(
            playerWon = result.playerWon == true,
            draw = result.playerWon == null,
            ratingDelta = delta,
            gold = if (result.playerWon == true) 50 else if (result.playerWon == null) 25 else 10,
            xp = if (result.playerWon == true) 25 else if (result.playerWon == null) 12 else 5
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GameColors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---- верхняя полоса: таймер, мана, рейтинг соперника ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GameColors.panel)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.arena_vs, stringResource(botNameRes(botId))),
                        color = GameColors.ink,
                        fontWeight = FontWeight.Bold
                    )
                    val secondsLeft = ((snapshot.timeLimitMs - snapshot.elapsedMs) / 1000).coerceAtLeast(0)
                    Text(
                        text = stringResource(R.string.arena_time, secondsLeft),
                        color = if (secondsLeft < 30) GameColors.danger else GameColors.dim
                    )
                }
                OutlinedButton(onClick = {
                    navController.popBackStack()
                }) { Text(stringResource(R.string.common_to_camp), color = GameColors.gold) }
            }
            ManaBar(mana = snapshot.manaPlayer, max = 10f)

            // ---- поле боя ----
            VectorArenaField(
                snapshot = snapshot,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )

            // ---- панель примера или рука ----
            val pendingData = snapshot.problem
            if (pendingData != null) {
                ProblemPanel(
                    problemText = formatProblem(navController.context, pendingData),
                    laneName = stringResource(
                        if (snapshot.selectedLane == ArenaLane.TOP) R.string.arena_line_top else R.string.arena_line_bottom
                    ),
                    answer = answer,
                    quotient = quotient,
                    remainder = remainder,
                    onAnswerChange = { answer = it },
                    onQuotientChange = { quotient = it },
                    onRemainderChange = { remainder = it },
                    onSubmit = {
                        val code = controller.submitAnswer(answer, quotient, remainder)
                        if (code == 0) {
                            answer = ""; quotient = ""; remainder = ""
                        }
                    },
                    onCancel = {
                        controller.cancelPending()
                        answer = ""; quotient = ""; remainder = ""
                    },
                    isRemainder = pendingData.operation == com.mathblade.core.Operation.REMAINDER
                )
            } else {
                HandRow(
                    hand = snapshot.hand,
                    mana = snapshot.manaPlayer,
                    onPick = { idx -> controller.selectCard(idx, selectedLane) }
                )
                LineChooser(
                    selected = selectedLane,
                    onSelect = { lane -> selectedLane = lane }
                )
            }
        }

        // ---- итог матча ----
        val result = snapshot.result
        if (result != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE612100C))
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = when (result.playerWon) {
                            true -> stringResource(R.string.arena_win)
                            false -> stringResource(R.string.arena_lose)
                            null -> stringResource(R.string.arena_draw)
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = if (result.playerWon == true) GameColors.gold else GameColors.ink,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = stringResource(R.string.arena_reward_text), color = GameColors.dim)
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(onClick = { navController.popBackStack() }) {
                        Text(stringResource(R.string.arena_again))
                    }
                }
            }
        }
    }
}

/** Простой контейнер-кнопка для списка соперников. */
@Composable
private fun Card5(title: String, subtitle: String, enabled: Boolean, lockedText: String?, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = GameColors.surfaceVariant,
            contentColor = GameColors.ink,
            disabledContainerColor = GameColors.panel,
            disabledContentColor = GameColors.dim
        )
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold)
                Text(
                    text = lockedText ?: subtitle,
                    fontSize = 13.sp,
                    color = if (lockedText == null) GameColors.dim else GameColors.danger
                )
            }
        }
    }
}

@Composable
private fun ManaBar(mana: Double, max: Float) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .padding(horizontal = 12.dp)
    ) {
        drawRoundRect(
            color = GameColors.line,
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        val w = (mana.toFloat() / max) * size.width
        drawRoundRect(
            color = GameColors.mana,
            size = Size(w.coerceAtLeast(0f), size.height),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
    }
}

@Composable
private fun HandRow(hand: List<String>, mana: Double, onPick: (Int) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GameColors.panel)
            .padding(8.dp)
    ) {
        Text(text = stringResource(R.string.arena_deploy_hint), color = GameColors.dim, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            hand.forEachIndexed { idx, cardId ->
                val card = ArenaCatalog.cardById(cardId)
                val affordable = card != null && mana >= card.manaCost
                Button(
                    onClick = { onPick(idx) },
                    enabled = affordable,
                    modifier = Modifier.weight(1f),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (affordable) GameColors.surfaceVariant else GameColors.panel,
                        contentColor = if (affordable) GameColors.ink else GameColors.dim
                    )
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(arenaCardNameRes(cardId)),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "${card?.manaCost ?: 0}",
                            color = GameColors.mana,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/** Две кнопки для выбора линии высадки. */
@Composable
private fun LineChooser(selected: ArenaLane?, onSelect: (ArenaLane) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        OutlinedButton(onClick = { onSelect(ArenaLane.TOP) }, modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.arena_line_top),
                color = if (selected == ArenaLane.TOP) GameColors.gold else GameColors.dim
            )
        }
        OutlinedButton(onClick = { onSelect(ArenaLane.BOTTOM) }, modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.arena_line_bottom),
                color = if (selected == ArenaLane.BOTTOM) GameColors.gold else GameColors.dim
            )
        }
    }
}

/** Панель ввода примера: текст, поля и две кнопки. */
@Composable
private fun ProblemPanel(
    problemText: String,
    laneName: String,
    answer: String,
    quotient: String,
    remainder: String,
    onAnswerChange: (String) -> Unit,
    onQuotientChange: (String) -> Unit,
    onRemainderChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
    isRemainder: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GameColors.panel)
            .padding(10.dp)
    ) {
        Text(
            text = stringResource(R.string.arena_problem, laneName),
            color = GameColors.dim,
            fontSize = 12.sp
        )
        Text(
            text = problemText,
            color = GameColors.ink,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        val colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = GameColors.ink,
            unfocusedTextColor = GameColors.ink,
            focusedBorderColor = GameColors.gold,
            unfocusedBorderColor = GameColors.line,
            cursorColor = GameColors.gold,
            focusedLabelColor = GameColors.dim,
            unfocusedLabelColor = GameColors.dim
        )
        if (isRemainder) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quotient,
                    onValueChange = onQuotientChange,
                    label = { Text(stringResource(R.string.battle_quotient_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = remainder,
                    onValueChange = onRemainderChange,
                    label = { Text(stringResource(R.string.battle_remainder_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            OutlinedTextField(
                value = answer,
                onValueChange = onAnswerChange,
                label = { Text(stringResource(R.string.battle_answer_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSubmit, modifier = Modifier.weight(2f)) {
                Text(stringResource(R.string.arena_deploy))
            }
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    }
}

// ================= Конструктор колоды =================

/**
 * Deck builder: choose exactly 8 of the unlocked arena cards. Locked
 * cards show the region that unlocks them.
 */
@Composable
fun ArenaDeckScreen(vm: GameViewModel, navController: androidx.navigation.NavController) {
    val unlockedRegion = vm.save.collectAsState().value.unlockedRegion
    val arenaPrefs = remember { ArenaPrefs(navController.context) }
    val scope = rememberCoroutineScope()
    val current by produceState<List<String>>(initialValue = emptyList()) {
        val saved = arenaPrefs.currentDeck()
        value = if (saved.isEmpty()) ArenaCatalog.DEFAULT_DECK else saved
    }
    var selection by remember(current) { mutableStateOf(current.take(8)) }

    FullscreenBackground(R.drawable.bg_camp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedButton(onClick = { navController.popBackStack() }) {
                Text(stringResource(R.string.common_back))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.arena_deck_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.arena_deck_count, selection.size),
                color = GameColors.dim
            )
            Spacer(modifier = Modifier.height(8.dp))
            for (card in ArenaCatalog.cards) {
                val unlockedCard = com.mathblade.core.ArenaCatalog.unlocked(card, unlockedRegion)
                val picked = card.id in selection
                Button(
                    onClick = {
                        selection = when {
                            picked -> selection - card.id
                            selection.size < 8 -> selection + card.id
                            else -> selection
                        }
                    },
                    enabled = unlockedCard || picked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = when {
                            picked -> GameColors.gold
                            unlockedCard -> GameColors.surfaceVariant
                            else -> GameColors.panel
                        },
                        contentColor = when {
                            picked -> Color.Black
                            unlockedCard -> GameColors.ink
                            else -> GameColors.dim
                        }
                    )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row {
                            Text(
                                text = stringResource(arenaCardNameRes(card.id)),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${card.manaCost}",
                                color = if (picked) Color(0xFF304050) else GameColors.mana
                            )
                        }
                        Text(
                            text = if (unlockedCard) {
                                stringResource(
                                    if (card.kind == com.mathblade.core.ArenaCardKind.UNIT) {
                                        R.string.arena_card_is_unit
                                    } else {
                                        R.string.arena_card_is_spell
                                    }
                                ) + " · " + stringResource(operationNameRes(card.operation))
                            } else {
                                stringResource(R.string.arena_card_locked, card.unlockRegion)
                            },
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    if (selection.size == 8) {
                        scope.launch {
                            arenaPrefs.saveDeck(selection)
                            navController.popBackStack()
                        }
                    }
                },
                enabled = selection.size == 8,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.arena_deck_save))
            }
        }
    }
}
