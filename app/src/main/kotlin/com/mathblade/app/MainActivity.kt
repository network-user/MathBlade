package com.mathblade.app

import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathblade.R
import com.mathblade.core.BOSS_MAX_HP
import com.mathblade.core.Duel
import com.mathblade.core.PLAYER_MAX_HP
import com.mathblade.core.Strike
import kotlin.random.Random

internal val Night = Color(0xFF101321)
internal val Ink = Color(0xFFF9EBD7)
internal val Gold = Color(0xFFF4D59A)
internal val Mint = Color(0xFF71F0C4)
internal val Muted = Color(0xFFB7BDD3)
internal val Ember = Color(0xFFFF9E9B)
internal val Panel = Color(0xFF1D2337)
internal val Stroke = Color(0xFF3B4865)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBar = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBar, navigationBarStyle = darkBar)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        setContent { MathBlade() }
    }
}

@Composable
private fun MathBlade() {
    var seed by rememberSaveable { mutableIntStateOf(23) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var hp by rememberSaveable { mutableIntStateOf(PLAYER_MAX_HP) }
    var bossHp by rememberSaveable { mutableIntStateOf(BOSS_MAX_HP) }
    var streak by rememberSaveable { mutableIntStateOf(0) }
    var screen by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val duel = Duel(seed, turn, hp, bossHp, streak)
    val hit = if (screen == 1 && selected != -1) duel.answer(selected) else null
    val current = hit?.next ?: duel
    val flash = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        flash.snapTo(0f)
        if (selected != -1) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(360))
        }
    }

    fun start() {
        seed = Random.nextInt()
        turn = 0
        hp = PLAYER_MAX_HP
        bossHp = BOSS_MAX_HP
        streak = 0
        selected = -1
        screen = 1
    }
    fun advance() {
        val next = hit?.next ?: return
        turn = next.turn
        hp = next.hp
        bossHp = next.bossHp
        streak = next.streak
        selected = -1
        if (next.isOver) screen = 2
    }

    BackHandler(screen != 0) { screen = 0; selected = -1 }
    MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Night, onBackground = Ink)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151D30), Night, Color(0xFF0D0E17))))) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                val max = Modifier.widthIn(max = 510.dp).fillMaxWidth()
                when (screen) {
                    0 -> StoryScreen(max, isIntro = true, state = duel, onPlay = ::start)
                    2 -> StoryScreen(max, isIntro = false, state = duel, onPlay = ::start)
                    else -> DuelScreen(max, duel, current, hit, selected, { flash.value },
                        pick = { option -> if (selected == -1) selected = option },
                        advance = ::advance, toTitle = { screen = 0; selected = -1 })
                }
            }
        }
    }
}

@Composable
internal fun Kicker(value: String, color: Color = Gold) {
    Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun MainButton(label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    Button(
        onClick = action, modifier = modifier.heightIn(min = 55.dp),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF082C28))
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
private fun StoryScreen(modifier: Modifier, isIntro: Boolean, state: Duel, onPlay: () -> Unit) {
    val won = state.bossHp == 0
    Column(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 27.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Kicker(stringResource(if (isIntro) R.string.chapter else if (won) R.string.won_badge else R.string.lost_badge))
        Spacer(Modifier.height(9.dp))
        Text(
            text = stringResource(if (isIntro) R.string.hero_title else if (won) R.string.win else R.string.lose),
            color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            fontSize = if (isIntro) 53.sp else 45.sp, lineHeight = 53.sp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(if (isIntro) R.string.hero_intro else if (won) R.string.won_description else R.string.lost_description),
            color = Muted, fontSize = 16.sp, lineHeight = 23.sp
        )
        Spacer(Modifier.height(20.dp))
        World(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.38f),
            phase = if (isIntro) 1 else state.phase,
            effect = { 0f }, success = true, defeated = !isIntro && won
        )
        if (!isIntro) {
            Spacer(Modifier.height(11.dp))
            Text(stringResource(R.string.summary_turns, state.turn), color = Gold, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(22.dp))
        MainButton(stringResource(if (isIntro) R.string.start else R.string.replay), Modifier.fillMaxWidth(), onPlay)
    }
}

@Composable
private fun DuelScreen(
    modifier: Modifier,
    duel: Duel,
    current: Duel,
    hit: Strike?,
    selected: Int,
    flash: () -> Float,
    pick: (Int) -> Unit,
    advance: () -> Unit,
    toTitle: () -> Unit,
) {
    val p = remember(duel) { duel.problem() }
    val shape = RoundedCornerShape(22.dp)
    val yourHealth = stringResource(R.string.hp_label, current.hp, PLAYER_MAX_HP)
    val enemyHealth = stringResource(R.string.boss_hp, current.bossHp, BOSS_MAX_HP)

    Column(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.back_label)
            OutlinedButton(
                onClick = toTitle,
                modifier = Modifier.size(48.dp).semantics { contentDescription = label },
                contentPadding = PaddingValues(0.dp)
            ) { Text("‹", fontSize = 27.sp, color = Ink) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Kicker(stringResource(R.string.phase, current.phase))
                Text(stringResource(R.string.enemy), color = Ink, fontFamily = FontFamily.Serif, fontSize = 24.sp)
            }
            Row(Modifier.semantics { contentDescription = yourHealth }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(PLAYER_MAX_HP) { i ->
                    Box(
                        Modifier.size(11.dp).background(
                            if (i < current.hp) Mint else Stroke, RoundedCornerShape(3.dp)
                        )
                    )
                }
            }
        }
        LinearProgressIndicator(
            progress = { current.bossHp.toFloat() / BOSS_MAX_HP },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
                .semantics { contentDescription = enemyHealth },
            color = if (current.phase == 3) Ember else Gold, trackColor = Stroke
        )
        World(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.45f),
            phase = current.phase, effect = flash,
            success = hit?.correct != false, defeated = current.bossHp == 0
        )
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Panel).border(1.dp, Stroke, shape).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Kicker(stringResource(R.string.prompt), Mint)
                if (current.streak > 0) Kicker(stringResource(R.string.streak, current.streak))
            }
            Text(p.expression + " = ?", color = Ink,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 43.sp)
            val message = when {
                hit == null -> stringResource(R.string.pick)
                hit.critical -> stringResource(R.string.critical, hit.dealt)
                hit.correct -> stringResource(R.string.hit, hit.dealt)
                else -> stringResource(R.string.miss) + " · " + stringResource(R.string.correct_answer, hit.answer)
            }
            Text(message, color = when { hit == null -> Muted; hit.correct -> Mint; else -> Ember }, fontSize = 14.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            p.choices.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option ->
                        val tint = when {
                            hit != null && option == hit.answer -> Mint
                            selected == option -> Ember
                            else -> Stroke
                        }
                        val buttonShape = RoundedCornerShape(12.dp)
                        OutlinedButton(
                            onClick = { pick(option) }, enabled = hit == null,
                            modifier = Modifier.weight(1f).heightIn(min = 49.dp)
                                .border(1.dp, tint, buttonShape),
                            shape = buttonShape,
                            border = null,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFF151B2B), contentColor = Ink, disabledContentColor = if (tint == Stroke) Muted else tint
                            )
                        ) { Text(option.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (hit != null) {
                Spacer(Modifier.height(2.dp))
                MainButton(
                    stringResource(if (current.isOver) R.string.finish else R.string.next),
                    Modifier.fillMaxWidth(), advance
                )
            }
        }
    }
}