package com.mathblade.app
import com.mathblade.R

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathblade.core.ArenaBots
import com.mathblade.core.ArenaCardKind
import com.mathblade.core.ArenaCatalog
import com.mathblade.core.ArenaLane
import com.mathblade.core.ArenaSide
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val ArenaInk = Color(0xFF12100C)
private val ArenaPaper = Color(0xFFF2EAD8)
private val ArenaGold = Color(0xFFD9A441)
private val ArenaMuted = GameColors.muted
private val ManaBlue = Color(0xFF5C8FD6)
private val PlayerRed = Color(0xFFB03030)
private val BotBlue = Color(0xFF3050B0)

// ================= Arena lobby =================

@Composable
fun ArenaScreen(vm: GameViewModel, navController: androidx.navigation.NavController) {
    val record by produceState<ArenaRecord?>(initialValue = null) {
        value = null
    }
    var loadedRecord by remember { mutableStateOf<ArenaRecord?>(null) }
    LaunchedEffect(Unit) {
        // Simple one-shot load through the prefs flow owned by a local instance.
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
                color = ArenaGold,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.arena_bots_title))
            for (bot in ArenaBots.bots) {
                val locked = bot.baseRating > (loadedRecord?.playerRating ?: 1000) + 300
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
                Text(text = stringResource(R.string.arena_history_empty), color = ArenaMuted)
            } else {
                for (entry in history.take(10)) {
                    Text(text = arenaHistoryLine(entry, navController), fontSize = 13.sp)
                }
            }
        }
    }
}

private fun arenaHistoryLine(entry: String, navController: androidx.navigation.NavController): String {
    // "date;W;+24;caravan"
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

// ================= Arena match =================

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
            Text(stringResource(R.string.common_loading), color = ArenaPaper)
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
            .background(ArenaInk)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---- top bar: timer, mana, bot rating ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ArenaInk.copy(alpha = 0.9f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.arena_vs, stringResource(botNameRes(botId))),
                        color = ArenaPaper,
                        fontWeight = FontWeight.Bold
                    )
                    val secondsLeft = ((snapshot.timeLimitMs - snapshot.elapsedMs) / 1000).coerceAtLeast(0)
                    Text(
                        text = stringResource(R.string.arena_time, secondsLeft),
                        color = if (secondsLeft < 30) Color(0xFFE07060) else ArenaMuted
                    )
                }
                OutlinedButton(onClick = {
                    navController.popBackStack()
                }) { Text(stringResource(R.string.common_to_camp), color = ArenaGold) }
            }
            ManaBar(mana = snapshot.manaPlayer, max = 10f)

            // ---- lanes canvas ----
            VectorArenaField(
                snapshot = snapshot,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )

            // ---- problem panel or hand ----
            val pendingData = snapshot.problem
            if (pendingData != null) {
                ProblemPanel(
                    problemText = formatProblem(navController.asContext(), pendingData),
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

        // ---- match result overlay ----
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
                        color = if (result.playerWon == true) ArenaGold else ArenaPaper,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = stringResource(R.string.arena_reward_text), color = ArenaMuted)
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(onClick = { navController.popBackStack() }) {
                        Text(stringResource(R.string.arena_again))
                    }
                }
            }
        }
    }
}

private fun androidx.navigation.NavController.asContext(): android.content.Context =
    this.context

/** Simple card container used across arena screens. */
@Composable
private fun Card5(title: String, subtitle: String, enabled: Boolean, lockedText: String?, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = Color(0xFF2A241C),
            contentColor = ArenaPaper,
            disabledContainerColor = Color(0xFF1A1610),
            disabledContentColor = ArenaMuted
        )
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold)
                Text(
                    text = lockedText ?: subtitle,
                    fontSize = 13.sp,
                    color = ArenaMuted.takeIf { lockedText == null } ?: Color(0xFFE07060)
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
            color = Color(0xFF3A3226),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        val w = (mana.toFloat() / max) * size.width
        drawRoundRect(
            color = ManaBlue,
            size = Size(w.coerceAtLeast(0f), size.height),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
    }
}

/**
 * The arena "field": two lanes drawn on Canvas. Units are circles with
 * school glyph initials; towers are rounded rects with hp bars. Player
 * side is on the left.
 */
@Composable
private fun ArenaFieldCanvas(snapshot: com.mathblade.core.ArenaSnapshot, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val laneH = h / 2f
        // Lanes background
        drawRoundRect(color = Color(0xFF1A1610), cornerRadius = CornerRadius(12f), topLeft = Offset(0f, 0f), size = Size(w, laneH - 4))
        drawRoundRect(color = Color(0xFF1A1610), cornerRadius = CornerRadius(12f), topLeft = Offset(0f, laneH + 4), size = Size(w, laneH - 4))
        // Princess towers + king stubs
        val towerW = 34.dp.toPx()
        val towerH = 64.dp.toPx()
        for (tower in snapshot.towers) {
            val cy = if (tower.lane == ArenaLane.TOP) laneH / 2 else laneH + laneH / 2
            val x = when {
                tower.side == ArenaSide.PLAYER && !tower.isKing -> w * 0.22f
                tower.side == ArenaSide.PLAYER && tower.isKing -> w * 0.05f
                tower.side == ArenaSide.BOT && !tower.isKing -> w * 0.78f
                else -> w * 0.95f
            }
            val color = when {
                tower.destroyed -> Color(0xFF333028)
                tower.side == ArenaSide.PLAYER -> PlayerRed
                else -> BotBlue
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x - towerW / 2, cy - towerH / 2),
                size = Size(towerW, towerH),
                cornerRadius = CornerRadius(8f)
            )
            val alive = tower.hp > 0
            if (alive) {
                // hp bar
                val frac = tower.hp.toFloat() / tower.maxHp.toFloat()
                drawRoundRect(
                    color = Color(0xFF3A3226),
                    topLeft = Offset(x - towerW / 2, cy + towerH / 2 + 4),
                    size = Size(towerW, 6f)
                )
                drawRoundRect(
                    color = ArenaGold,
                    topLeft = Offset(x - towerW / 2, cy + towerH / 2 + 4),
                    size = Size(towerW * frac.coerceIn(0f, 1f), 6f)
                )
                if (tower.shieldHp > 0) {
                    drawRoundRect(
                        color = ManaBlue,
                        topLeft = Offset(x - towerW / 2, cy - towerH / 2 - 6),
                        size = Size(towerW, 4f)
                    )
                }
            }
        }
        // Units
        for (unit in snapshot.units) {
            val cy = if (unit.lane == ArenaLane.TOP) laneH / 2 else laneH + laneH / 2
            val cx = (w * (0.04f + 0.92f * unit.p.toFloat()))
            val card = ArenaCatalog.cardById(unit.cardId)
            val radius = when (card?.kind) {
                ArenaCardKind.UNIT -> when {
                    card.id == "squire" || card.id == "archmage" -> 12.dp.toPx()
                    card.id == "sprinter" -> 7.dp.toPx()
                    else -> 10.dp.toPx()
                }
                ArenaCardKind.BUILDING -> 13.dp.toPx()
                else -> 8.dp.toPx()
            }
            val color = if (unit.side == ArenaSide.PLAYER) PlayerRed else BotBlue
            drawCircle(color = color, radius = radius, center = Offset(cx, cy))
            drawCircle(
                color = ArenaPaper.copy(alpha = 0.25f),
                radius = radius * (1.05f + 0.05f * ((snapshot.elapsedMs / 300) % 2)),
                center = Offset(cx, cy)
            )
            // hp pips
            val frac = unit.hp.toFloat() / unit.maxHp.coerceAtLeast(1)
            drawRoundRect(
                color = Color(0xFF3A3226),
                topLeft = Offset(cx - radius, cy - radius - 6),
                size = Size(radius * 2, 4f)
            )
            drawRoundRect(
                color = ArenaGold,
                topLeft = Offset(cx - radius, cy - radius - 6),
                size = Size(radius * 2 * frac.coerceIn(0f, 1f), 4f)
            )
            if (unit.slow) {
                drawCircle(color = ManaBlue.copy(alpha = 0.5f), radius = radius + 4, center = Offset(cx, cy))
            }
        }
    }
}

@Composable
private fun HandRow(hand: List<String>, mana: Double, onPick: (Int) -> Unit) {
    Column(modifier = Modifier
        .fillMaxWidth()
        .background(ArenaInk.copy(alpha = 0.92f))
        .padding(8.dp)
    ) {
        Text(text = stringResource(R.string.arena_deploy_hint), color = ArenaMuted, fontSize = 12.sp)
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
                        containerColor = if (affordable) Color(0xFF2A241C) else Color(0xFF1A1610),
                        contentColor = if (affordable) ArenaPaper else ArenaMuted
                    )
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(arenaCardNameRes(cardId)),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        Text(text = "${card?.manaCost ?: 0}", color = ManaBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Two buttons for choosing the deployment lane. */
@Composable
private fun LineChooser(selected: ArenaLane?, onSelect: (ArenaLane) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        OutlinedButton(onClick = { onSelect(ArenaLane.TOP) }, modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.arena_line_top),
                color = if (selected == ArenaLane.TOP) ArenaGold else ArenaMuted
            )
        }
        OutlinedButton(onClick = { onSelect(ArenaLane.BOTTOM) }, modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.arena_line_bottom),
                color = if (selected == ArenaLane.BOTTOM) ArenaGold else ArenaMuted
            )
        }
    }
}

/** Problem entry panel: text + number inputs, submit and cancel. */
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
            .background(ArenaInk.copy(alpha = 0.96f))
            .padding(10.dp)
    ) {
        Text(
            text = stringResource(R.string.arena_problem, laneName),
            color = ArenaMuted,
            fontSize = 12.sp
        )
        Text(
            text = problemText,
            color = ArenaPaper,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        val colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = ArenaPaper, unfocusedTextColor = ArenaPaper,
            focusedBorderColor = ArenaGold, unfocusedBorderColor = ArenaMuted,
            cursorColor = ArenaGold, focusedLabelColor = ArenaMuted, unfocusedLabelColor = ArenaMuted
        )
        if (isRemainder) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quotient, onValueChange = onQuotientChange,
                    label = { Text(stringResource(R.string.battle_quotient_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, colors = colors, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = remainder, onValueChange = onRemainderChange,
                    label = { Text(stringResource(R.string.battle_remainder_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, colors = colors, modifier = Modifier.weight(1f)
                )
            }
        } else {
            OutlinedTextField(
                value = answer, onValueChange = onAnswerChange,
                label = { Text(stringResource(R.string.battle_answer_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth()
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

// ================= Deck screen =================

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
                color = ArenaMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            for (card in ArenaCatalog.cards) {
                val unlockedCard = com.mathblade.core.ArenaCatalog.unlocked(card, unlockedRegion)
                val picked = card.id in selection
                Button(
                    onClick = {
                        selection = if (picked) {
                            selection - card.id
                        } else if (selection.size < 8) {
                            selection + card.id
                        } else {
                            selection
                        }
                    },
                    enabled = unlockedCard || picked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = when {
                            picked -> ArenaGold
                            unlockedCard -> Color(0xFF2A241C)
                            else -> Color(0xFF1A1610)
                        },
                        contentColor = when {
                            picked -> Color.Black
                            unlockedCard -> ArenaPaper
                            else -> ArenaMuted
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
                            Text(text = "${card.manaCost}", color = if (picked) Color(0xFF304050) else ManaBlue)
                        }
                        Text(
                            text = when {
                                unlockedCard -> stringResource(
                                    if (card.kind == ArenaCardKind.UNIT) R.string.arena_card_is_unit else R.string.arena_card_is_spell
                                ) + " · " + stringResource(com.mathblade.core.Operation.ADD.let { operationNameRes(card.operation) })
                                else -> stringResource(R.string.arena_card_locked, card.unlockRegion)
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
