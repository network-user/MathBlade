package com.mathblade.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mathblade.R
import com.mathblade.core.*

private val card = RoundedCornerShape(18.dp)
private val key = RoundedCornerShape(12.dp)
private val keyFill = Color(0xFF202941)
private val onMint = Color(0xFF082C28)

internal fun multiplier(percent: Int): String =
    if (percent % 100 == 0) "×${percent / 100}" else "×${percent / 100},${(percent % 100).toString().padStart(2, '0').trimEnd('0')}"

@Composable
private fun Encounter.nameText() = stringResource(when (this) {
    Encounter.WATCHER -> R.string.enemy_1
    Encounter.SENTINEL -> R.string.enemy_2
    Encounter.TITAN -> R.string.enemy_3
})

@Composable
private fun Difficulty.nameText() = stringResource(when (this) {
    Difficulty.PRACTICE -> R.string.practice
    Difficulty.RUNE -> R.string.rune
    Difficulty.MASTER -> R.string.master
})

@Composable
private fun Slot.nameText() = stringResource(when (this) {
    Slot.WEAPON -> R.string.weapon
    Slot.ARMOR -> R.string.armor
    Slot.CHARM -> R.string.charm
})

@Composable
private fun Gear.nameText() = stringResource(when (this) {
    Gear.WOOD -> R.string.gear_wood
    Gear.IRON -> R.string.gear_iron
    Gear.EMBER -> R.string.gear_ember
    Gear.CLOTH -> R.string.gear_cloth
    Gear.CHAIN -> R.string.gear_chain
    Gear.PLATE -> R.string.gear_plate
    Gear.SEED -> R.string.gear_seed
    Gear.AMBER -> R.string.gear_amber
    Gear.MOON -> R.string.gear_moon
})

@Composable
private fun Gear.stat() = stringResource(when (slot) {
    Slot.WEAPON -> R.string.stat_damage
    Slot.ARMOR -> R.string.stat_incoming
    Slot.CHARM -> R.string.stat_time
}, multiplier(multiplier))

@Composable
private fun Kicker(value: String, color: Color = Gold) {
    Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

@Composable
private fun Heading(value: String, big: Boolean = true) {
    Text(value, color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
        fontSize = if (big) 35.sp else 25.sp, lineHeight = if (big) 40.sp else 31.sp)
}

@Composable
private fun Action(label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    Button(onClick = action, modifier = modifier.heightIn(min = 50.dp), shape = key,
        colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = onMint)
    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
private fun Back(action: () -> Unit) {
    val label = stringResource(R.string.back_label)
    OutlinedButton(onClick = action, modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        contentPadding = PaddingValues(0.dp), border = BorderStroke(1.dp, Stroke), shape = key
    ) { Text("‹", fontSize = 26.sp, color = Ink) }
}

@Composable
private fun Bar(value: Float, color: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, color = color, trackColor = Stroke,
        modifier = modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(8.dp)))
}

@Composable
internal fun Camp(
    modifier: Modifier, career: Career, gear: Loadout, difficulty: Difficulty, enemy: Encounter,
    onDifficulty: (Difficulty) -> Unit, onEnemy: (Encounter) -> Unit, onGear: () -> Unit, onFight: () -> Unit
) {
    Column(modifier.fillMaxHeight().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Column(Modifier.weight(1f, fill = true).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(stringResource(R.string.brand))
                    Heading(stringResource(R.string.camp))
                }
                Column(Modifier.widthIn(min = 92.dp, max = 116.dp)) {
                    Kicker(stringResource(R.string.level, career.level), Mint)
                    Text(stringResource(R.string.level_xp, career.levelProgress, XP_PER_LEVEL), color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(5.dp))
                    Bar(career.levelProgress.toFloat() / XP_PER_LEVEL, Mint)
                }
            }
            World(Modifier.fillMaxWidth().aspectRatio(2.08f), 1, { 0f }, success = true, defeated = false,
                gear = gear, enemy = enemy, portrait = true)
            OutlinedButton(onClick = onGear, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                border = BorderStroke(1.dp, Stroke), shape = key) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.armory), fontWeight = FontWeight.Bold, color = Ink)
                    Text(stringResource(R.string.gear_summary, multiplier(gear.weapon.multiplier), multiplier(gear.armor.multiplier), multiplier(gear.charm.multiplier)),
                        fontSize = 12.sp, color = Muted)
                }
                Text("›", fontSize = 24.sp, color = Mint)
            }
            Kicker(stringResource(R.string.pick_difficulty))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Difficulty.entries.forEach { option ->
                    val chosen = option == difficulty
                    OutlinedButton(
                        onClick = { onDifficulty(option) },
                        modifier = Modifier.weight(1f).heightIn(min = 58.dp),
                        shape = key, border = BorderStroke(1.dp, if (chosen) Mint else Stroke),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 5.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (chosen) Color(0xFF1E373C) else Panel)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(option.nameText(), color = if (chosen) Mint else Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(multiplier(option.power), color = if (chosen) Mint else Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Text(stringResource(when (difficulty) {
                Difficulty.PRACTICE -> R.string.practice_hint
                Difficulty.RUNE -> R.string.rune_hint
                Difficulty.MASTER -> R.string.master_hint
            }), fontSize = 13.sp, color = Muted)
            Kicker(stringResource(R.string.pick_enemy))
            Encounter.entries.forEach { option ->
                val allowed = career.canFight(option)
                val chosen = option == enemy
                OutlinedButton(onClick = { onEnemy(option) }, enabled = allowed,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = key,
                    border = BorderStroke(1.dp, if (chosen) Mint else Stroke),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)) {
                    Text(option.nameText(), Modifier.weight(1f), color = if (allowed) Ink else Muted)
                    Text(if (allowed) stringResource(R.string.health, option.maxHp) else stringResource(R.string.locked), fontSize = 12.sp,
                        color = if (chosen) Mint else Muted)
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Action(stringResource(R.string.fight), Modifier.fillMaxWidth(), onFight)
    }
}

@Composable
internal fun Armory(
    modifier: Modifier, career: Career, gear: Loadout, onBack: () -> Unit, equip: (Gear) -> Unit
) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Back(onBack)
            Column {
                Kicker(stringResource(R.string.level, career.level), Mint)
                Heading(stringResource(R.string.armory), big = false)
            }
        }
        World(Modifier.fillMaxWidth().aspectRatio(2.15f), 1, { 0f }, success = true, defeated = false,
            gear = gear, enemy = Encounter.WATCHER, portrait = true)
        Slot.entries.forEach { slot ->
            Kicker(slot.nameText())
            Gear.entries.filter { it.slot == slot }.forEach { piece ->
                val chosen = gear[slot] == piece
                val open = career.level >= piece.atLevel
                OutlinedButton(onClick = { equip(piece) }, enabled = open && !chosen,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = key,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    border = BorderStroke(1.dp, if (chosen) Mint else Stroke)) {
                    Column(Modifier.weight(1f)) {
                        Text(piece.nameText(), color = if (open) Ink else Muted, fontWeight = FontWeight.Bold)
                        Text(piece.stat(), color = if (chosen) Mint else Muted, fontSize = 12.sp)
                    }
                    Text(when {
                        chosen -> stringResource(R.string.equipped)
                        open -> stringResource(R.string.equip)
                        else -> stringResource(R.string.level, piece.atLevel)
                    }, color = if (open) Mint else Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun Battle(
    modifier: Modifier, duel: Duel, current: Duel, hit: Strike?, flash: () -> Float, typed: String,
    elapsed: Long, lastDamage: Int, digit: (String) -> Unit, erase: () -> Unit, submit: () -> Unit,
    advance: () -> Unit, toCamp: () -> Unit
) {
    val ongoing = hit == null
    val timeLeft = (duel.limitMs - elapsed).coerceIn(0L, duel.limitMs)
    val hitMessage = when {
        hit == null && lastDamage > 0 -> stringResource(R.string.previous_damage, lastDamage)
        hit == null -> stringResource(R.string.enter_hint)
        hit.correct -> stringResource(if (hit.critical) R.string.critical else R.string.hit, hit.dealt, multiplier(hit.speed))
        hit.expired -> stringResource(R.string.timeout, hit.received)
        else -> stringResource(R.string.miss, hit.received)
    }
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Back(toCamp)
            Column(Modifier.weight(1f)) {
                Kicker(stringResource(R.string.phase, current.phase))
                Heading(duel.enemy.nameText(), big = false)
            }
            Text(stringResource(R.string.your_health, current.hp), color = if (current.hp > 14) Mint else Ember,
                fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        val enemyHealth = stringResource(R.string.enemy_health, current.bossHp, duel.enemy.maxHp)
        Bar(current.bossHp.toFloat() / duel.enemy.maxHp, if (current.phase == 3) Ember else Gold,
            Modifier.semantics { contentDescription = enemyHealth })
        World(Modifier.fillMaxWidth().aspectRatio(2.08f), current.phase, flash, hit?.correct != false,
            current.bossHp == 0, gear = duel.loadout, enemy = duel.enemy)
        Column(Modifier.fillMaxWidth().clip(card).background(Panel).border(1.dp, Stroke, card).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Kicker(stringResource(R.string.in_battle, duel.difficulty.nameText(), multiplier(duel.difficulty.power)), color = Mint)
                if (current.streak > 0) Kicker(stringResource(R.string.streak, current.streak))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(duel.problem().expression + " =", color = Ink, fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp)
                val desc = if (typed.isEmpty()) stringResource(R.string.answer_blank) else stringResource(R.string.answer_entered, typed)
                Text(typed.ifEmpty { "?" }, color = if (hit?.correct == false) Ember else Mint,
                    fontSize = 31.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(key).background(Color(0xFF111827)).padding(horizontal = 8.dp, vertical = 1.dp)
                        .semantics { contentDescription = desc })
            }
            if (duel.limitMs > 0L) {
                val timerColor = if (timeLeft < 4500) Ember else Mint
                Bar(timeLeft.toFloat() / duel.limitMs, timerColor)
                Text(stringResource(R.string.seconds_left, (timeLeft + 999) / 1000), fontSize = 13.sp, color = timerColor)
            }
            Text(hitMessage, color = if (hit?.correct == false) Ember else if (hit != null) Mint else Muted,
                fontSize = 13.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (hit?.correct == false) {
                Text(stringResource(R.string.correct_answer, hit.answer), fontSize = 15.sp, color = Ink, fontWeight = FontWeight.Bold)
            }
        }
        if (hit != null && (!hit.correct || current.isOver)) {
            Action(stringResource(if (current.isOver) R.string.finish else R.string.next), Modifier.fillMaxWidth(), advance)
        } else {
            NumberPad(ongoing, typed.isNotEmpty(), digit, erase, submit)
        }
    }
}

@Composable
private fun NumberPad(enabled: Boolean, hasInput: Boolean, digit: (String) -> Unit, erase: () -> Unit, submit: () -> Unit) {
    val eraseLabel = stringResource(R.string.erase)
    val submitLabel = stringResource(R.string.submit)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓")).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                row.forEach { value ->
                    val special = value == "⌫" || value == "✓"
                    val label = if (value == "⌫") eraseLabel else if (value == "✓") submitLabel else null
                    Button(
                        onClick = { when (value) { "⌫" -> erase(); "✓" -> submit(); else -> digit(value) } },
                        enabled = enabled && (!special || hasInput),
                        shape = key, contentPadding = PaddingValues(1.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).then(
                            if (label != null) Modifier.semantics { contentDescription = label } else Modifier
                        ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (value == "✓") Mint else keyFill,
                            contentColor = if (value == "✓") onMint else Ink,
                            disabledContainerColor = if (value == "✓") Color(0xFF21413F) else keyFill,
                            disabledContentColor = Muted
                        )
                    ) { Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
                }
            }
        }
    }
}

@Composable
internal fun Results(modifier: Modifier, duel: Duel, career: Career, gained: Int, toCamp: () -> Unit, again: () -> Unit) {
    val won = duel.bossHp == 0
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp, Alignment.CenterVertically)) {
        Kicker(stringResource(if (won) R.string.won_badge else R.string.lost_badge), if (won) Mint else Ember)
        Heading(stringResource(if (won) R.string.win else R.string.lose))
        World(Modifier.fillMaxWidth().aspectRatio(1.7f), duel.phase, { 0f }, true, won, gear = duel.loadout, enemy = duel.enemy)
        if (won) {
            Heading(stringResource(R.string.xp_reward, gained), big = false)
            Kicker(stringResource(R.string.level, career.level))
            Text(stringResource(R.string.camp_reward), color = Muted)
        } else {
            Text(stringResource(R.string.lost_description), color = Muted)
        }
        Text(stringResource(R.string.summary_turns, duel.turn), color = Muted)
        Action(stringResource(if (won) R.string.to_camp else R.string.replay), Modifier.fillMaxWidth(), if (won) toCamp else again)
        if (!won) TextButton(onClick = toCamp, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.to_camp)) }
    }
}