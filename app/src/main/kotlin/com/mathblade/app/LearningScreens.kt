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
import com.mathblade.core.*

private val card = RoundedCornerShape(17.dp)
internal val Topic.boss: Encounter get() = when (this) {
    Topic.SUMS -> Encounter.WATCHER
    Topic.PRODUCTS -> Encounter.SENTINEL
    Topic.QUOTIENTS -> Encounter.TITAN
    Topic.POWERS -> Encounter.ASTRAL
}

@Composable
internal fun Topic.label() = stringResource(when (this) {
    Topic.SUMS -> R.string.topic_sums
    Topic.PRODUCTS -> R.string.topic_products
    Topic.QUOTIENTS -> R.string.topic_quotients
    Topic.POWERS -> R.string.topic_powers
})

@Composable
internal fun Topic.lessonHint() = stringResource(when (this) {
    Topic.SUMS -> R.string.hint_sums
    Topic.PRODUCTS -> R.string.hint_products
    Topic.QUOTIENTS -> R.string.hint_quotients
    Topic.POWERS -> R.string.hint_powers
})
@Composable
private fun SelfLevel.label() = stringResource(when (this) {
    SelfLevel.BEGINNING -> R.string.self_beginning
    SelfLevel.CONFIDENT -> R.string.self_confident
    SelfLevel.CHALLENGE -> R.string.self_challenge
})

@Composable
internal fun PlacementStart(modifier: Modifier, choose: (SelfLevel) -> Unit) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        Kicker(stringResource(R.string.new_journey))
        Heading(stringResource(R.string.placement_title))
        Text(stringResource(R.string.placement_intro), color = Muted, fontSize = 17.sp, lineHeight = 24.sp)
        Spacer(Modifier.height(8.dp))
        for (level in SelfLevel.entries) {
            OutlinedButton(onClick = { choose(level) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                shape = card, border = BorderStroke(1.dp, Stroke),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Panel, contentColor = Ink)) {
                Text(level.label(), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("›", color = Mint, fontSize = 22.sp)
            }
        }
        Text(stringResource(R.string.placement_no_penalty), color = Muted, fontSize = 13.sp)
    }
}

@Composable
internal fun TaskScreen(
    modifier: Modifier, title: String, caption: String, problem: Problem, typed: String,
    index: Int, total: Int, feedback: Boolean?, digit: (String) -> Unit, erase: () -> Unit,
    submit: () -> Unit, skip: (() -> Unit)? = null, advance: () -> Unit
) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Kicker(stringResource(R.string.task_progress, index + 1, total), Mint)
        Heading(title)
        Bar((index + 1) / total.toFloat(), Mint)
        Text(caption, color = Muted)
        Column(Modifier.fillMaxWidth().clip(card).background(Panel).border(1.dp, Stroke, card).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(problem.expression + " =", color = Ink, fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold, fontSize = 37.sp)
            val a11y = if (typed.isBlank()) stringResource(R.string.answer_blank) else stringResource(R.string.answer_entered, typed)
            Text(typed.ifBlank { "?" }, color = if (feedback == false) Ember else Mint, fontSize = 32.sp,
                modifier = Modifier.fillMaxWidth().clip(card).background(Night).padding(horizontal = 12.dp, vertical = 7.dp)
                    .semantics { contentDescription = a11y })
            if (feedback != null) {
                val line = stringResource(if (feedback) R.string.study_correct else R.string.study_explanation)
                Text(line, color = if (feedback) Mint else Ember,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Text(problem.workedExample(), color = Ink, fontSize = 16.sp)
            }
        }
        if (feedback == null) {
            NumberPad(true, typed.isNotEmpty(), digit, erase, submit)
            if (skip != null) TextButton(onClick = skip, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.skip_question), color = Muted)
            }
        } else {
            Action(stringResource(if (index + 1 == total) R.string.study_result else R.string.next), Modifier.fillMaxWidth(), advance)
        }
    }
}

@Composable
internal fun PlacementResult(modifier: Modifier, path: StudyProgress, practice: () -> Unit, explore: () -> Unit) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        Kicker(stringResource(R.string.journey_ready), Mint)
        Heading(stringResource(R.string.placement_start_at, path.currentTopic.label()))
        Text(stringResource(R.string.placement_reason, path.weakest.label()), color = Muted)
        Topic.entries.forEach { topic ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(topic.label(), color = Ink)
                Text(stringResource(when (path.skill[topic.ordinal]) {
                    0 -> R.string.no_signal
                    in 1..11 -> R.string.needs_practice
                    else -> if (topic.ordinal < path.chapter) R.string.baseline_solid else R.string.review
                }), color = Muted, fontSize = 13.sp)
            }
        }
        Action(stringResource(R.string.start_practice), Modifier.fillMaxWidth(), practice)
        TextButton(onClick = explore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.view_route)) }
    }
}

@Composable
internal fun Atlas(modifier: Modifier, career: Career, gear: Loadout, path: StudyProgress, shards: Int,
                   practice: () -> Unit, boss: () -> Unit, armory: () -> Unit) {
    val enemy = if (path.endless) Encounter.ARCHIVE else path.currentTopic.boss
    Column(modifier.fillMaxHeight().padding(15.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(stringResource(R.string.study_brand))
                    Heading(stringResource(R.string.atlas))
                }
                OutlinedButton(onClick = armory, shape = card, border = BorderStroke(1.dp, Stroke),
                    modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.armory), color = Mint) }
            }
            World(Modifier.fillMaxWidth().aspectRatio(2.03f), 1, { 0f }, success = true, defeated = false,
                gear = gear, enemy = enemy, portrait = true)
            Column(Modifier.fillMaxWidth().clip(card).background(Panel).border(1.dp, Stroke, card).padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Kicker(stringResource(R.string.current_goal), Mint)
                Heading(if (path.endless) stringResource(R.string.expedition_title, path.expedition.toLong() + 1) else path.currentTopic.label(), big = false)
                Text(if (path.endless) stringResource(R.string.expedition_hint, path.weakest.label()) else
                    stringResource(if (path.practiced) R.string.road_ready else R.string.road_study, path.weakest.label()), color = Muted)
                Text(enemy.storyBrief(), color = Ink, fontSize = 14.sp)
                Text(stringResource(R.string.travel_xp, career.level, career.levelProgress, XP_PER_LEVEL), color = Gold, fontSize = 12.sp)
                Bar(career.levelProgress.toFloat() / XP_PER_LEVEL, Gold)
                if (shards > 0) Text(stringResource(R.string.forge_shards, shards), color = Mint, fontSize = 13.sp)
            }
            Topic.entries.forEachIndexed { index, topic ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}  ${topic.label()}", fontSize = 15.sp, color = if (index > path.chapter) Muted else Ink)
                    Kicker(stringResource(when {
                        index < path.chapter -> R.string.chapter_passed
                        index == path.chapter -> R.string.chapter_active
                        else -> R.string.chapter_locked
                    }), if (index == path.chapter) Mint else Muted)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.expedition), fontSize = 15.sp, color = if (path.endless) Ink else Muted)
                Kicker(stringResource(if (path.endless) R.string.chapter_active else R.string.chapter_locked), if (path.endless) Mint else Muted)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (path.practiced) {
            Action(stringResource(R.string.challenge_boss), Modifier.fillMaxWidth(), boss)
            TextButton(onClick = practice, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.start_practice)) }
        } else {
            Action(stringResource(R.string.start_practice), Modifier.fillMaxWidth(), practice)
        }
    }
}

@Composable
internal fun PracticeReport(modifier: Modifier, path: StudyProgress, correct: Int, boss: () -> Unit, again: () -> Unit, back: () -> Unit) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        Kicker(stringResource(R.string.training_finished))
        Heading(stringResource(R.string.train_score, correct, PRACTICE_SIZE))
        Text(stringResource(if (path.practiced) R.string.gate_open else R.string.gate_more), color = Muted)
        Text(stringResource(R.string.study_trains, path.weakest.label()), color = Mint)
        Action(stringResource(if (path.practiced) R.string.challenge_boss else R.string.try_practice_again),
            Modifier.fillMaxWidth(), if (path.practiced) boss else again)
        TextButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.view_route)) }
    }
}

@Composable
internal fun ChallengeSelect(modifier: Modifier, path: StudyProgress, back: () -> Unit, choose: (Difficulty) -> Unit) {
    val enemy = if (path.endless) Encounter.ARCHIVE else path.currentTopic.boss
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Back(back)
            Column { Kicker(stringResource(R.string.challenge_title)); Heading(enemy.nameText(), big = false) }
        }
        Text(enemy.storyBrief(), color = Ink)
        Text(enemy.bossRule(), color = Mint)
        Text(stringResource(R.string.choose_every_battle), color = Muted)
        for (difficulty in Difficulty.entries) {
            val available = difficulty != Difficulty.MASTER || path.chapter >= 1
            OutlinedButton(onClick = { choose(difficulty) }, enabled = available,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp), shape = card, border = BorderStroke(1.dp, Stroke),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Panel)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(difficulty.nameText(), color = if (available) Ink else Muted, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(if (!available) stringResource(R.string.master_locked) else if (difficulty.seconds == 0) stringResource(R.string.no_clock)
                    else stringResource(R.string.time_per_problem, difficulty.seconds), color = Muted, fontSize = 13.sp)
                }
                Text(multiplier(difficulty.power), color = if (available) Mint else Muted, fontWeight = FontWeight.Bold)
            }
        }
    }
}