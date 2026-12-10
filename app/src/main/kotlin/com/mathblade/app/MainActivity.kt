package com.mathblade.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mathblade.R
import com.mathblade.core.*
import kotlinx.coroutines.delay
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
        val progress = getSharedPreferences("mathblade_mental_rpg", Context.MODE_PRIVATE)
        setContent { MathBlade(progress, lifecycle) }
    }
}

private data class Learner(
    val career: Career,
    val gear: Loadout,
    val path: StudyProgress,
    val placed: Boolean,
    val shards: Int,
) {
    companion object {
        fun read(prefs: SharedPreferences): Learner {
            val career = Career(prefs.getInt("xp", 0).coerceIn(0, 999_999), prefs.getInt("cleared", 0).coerceIn(0, 3))
            val gear = Slot.entries.fold(Loadout(temper = Slot.entries.map {
                prefs.getInt("forge_" + it.name, 0).coerceIn(0, MAX_FORGE_RANK)
            })) { set, slot ->
                val part = Gear.entries.firstOrNull { it.name == prefs.getString(slot.name, "") && it.slot == slot }
                if (part != null) set.equip(part, career.level) else set
            }
            val path = StudyProgress(
                chapter = prefs.getInt("study_chapter", 0).coerceIn(0, Topic.entries.size),
                skill = Topic.entries.map { prefs.getInt("study_" + it.name, 0).coerceIn(0, MAX_SKILL) },
                practiced = prefs.getBoolean("study_ready", false),
                expedition = prefs.getInt("study_expedition", 0).coerceAtLeast(0),
            )
            val carryover = if (career.xp >= XP_PER_LEVEL) 2 else 0
            return Learner(career, gear, path, prefs.getBoolean("study_placed", false),
                prefs.getInt("forge_shards", carryover).coerceIn(0, MAX_SHARDS))
        }
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit().putInt("xp", career.xp)
            .putInt("study_chapter", path.chapter).putBoolean("study_ready", path.practiced)
            .putInt("forge_shards", shards).putInt("study_expedition", path.expedition).putBoolean("study_placed", placed).apply {
                for (topic in Topic.entries) putInt("study_" + topic.name, path.skill[topic.ordinal])
                for (slot in Slot.entries) {
                    putString(slot.name, gear[slot].name)
                    putInt("forge_" + slot.name, gear.rank(slot))
                }
            }.apply()
    }

    fun award(amount: Int) = copy(career = career.copy(xp = (career.xp + amount).coerceAtMost(999_999)))
}

private enum class Page { ATLAS, BATTLE, RESULT, ARMORY, CHALLENGE, PLACEMENT, PRACTICE, PRACTICE_REPORT, INTRO, PLACED }

private class TurnClock(private val lifecycle: Lifecycle) {
    private var runningSince: Long? = null
    fun start() {
        runningSince = if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) SystemClock.elapsedRealtime() else null
    }
    fun elapsed(): Long = runningSince?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) } ?: 0L
    fun pause(): Long = elapsed().also { runningSince = null }
}

@Composable
private fun MathBlade(prefs: SharedPreferences, lifecycle: Lifecycle) {
    var profile by remember { mutableStateOf(Learner.read(prefs)) }
    var pageIndex by rememberSaveable { mutableIntStateOf(if (profile.placed) Page.ATLAS.ordinal else Page.INTRO.ordinal) }
    val page = Page.entries[pageIndex]
    fun open(value: Page) { pageIndex = value.ordinal }

    var self by rememberSaveable { mutableIntStateOf(0) }
    var diagnostics by rememberSaveable { mutableStateOf("") }
    var drillSeed by rememberSaveable { mutableIntStateOf(0) }
    var drillIndex by rememberSaveable { mutableIntStateOf(0) }
    var drillPassed by rememberSaveable { mutableIntStateOf(0) }
    var drillFeedback by rememberSaveable { mutableIntStateOf(-1) }
    var input by rememberSaveable { mutableStateOf("") }

    var difficultySlot by rememberSaveable { mutableIntStateOf(Difficulty.PRACTICE.ordinal) }
    var battleStage by rememberSaveable { mutableIntStateOf(0) }
    var battleWave by rememberSaveable { mutableIntStateOf(0) }
    var battleBand by rememberSaveable { mutableIntStateOf(0) }
    var battleHp by rememberSaveable { mutableIntStateOf(Encounter.WATCHER.maxHp) }
    var seed by rememberSaveable { mutableIntStateOf(0) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var hp by rememberSaveable { mutableIntStateOf(PLAYER_MAX_HP) }
    var bossHp by rememberSaveable { mutableIntStateOf(Encounter.WATCHER.maxHp) }
    var streak by rememberSaveable { mutableIntStateOf(0) }
    var submitted by rememberSaveable { mutableIntStateOf(-1) }
    var submittedMs by rememberSaveable { mutableLongStateOf(0L) }
    var carriedMs by rememberSaveable { mutableLongStateOf(0L) }
    var displayMs by remember { mutableLongStateOf(0L) }
    var gained by rememberSaveable { mutableIntStateOf(0) }
    var earnedShards by rememberSaveable { mutableIntStateOf(0) }
    var lastDamage by rememberSaveable { mutableIntStateOf(0) }

    val subject = Topic.entries.getOrNull(battleStage)
    val enemy = subject?.boss ?: Encounter.ARCHIVE
    val duel = Duel(seed, Difficulty.entries[difficultySlot], enemy, profile.gear, turn, hp, bossHp, streak,
        subject, battleBand, battleWave, battleHp)
    val hit = if (page == Page.BATTLE && submitted != -1) duel.answer(submitted.takeIf { it >= 0 }, submittedMs) else null
    val current = hit?.next ?: duel
    val flash = remember { Animatable(0f) }
    val clock = remember(lifecycle) { TurnClock(lifecycle) }

    fun save(update: Learner) {
        profile = update
        update.save(prefs)
    }
    fun acceptPlacement(entered: Int?) {
        if (diagnostics.length >= PLACEMENT_SIZE) return
        val rank = SelfLevel.entries[self]
        val p = diagnosticQuestion(diagnostics.length, rank)
        diagnostics += if (entered == p.result) "1" else "0"
        input = ""
        if (diagnostics.length == PLACEMENT_SIZE) {
            save(profile.copy(placed = true, path = StudyProgress.place(diagnostics.map { it == '1' }, rank)))
            open(Page.PLACED)
        }
    }
    fun startPractice() {
        drillSeed = Random.nextInt()
        drillIndex = 0
        drillPassed = 0
        drillFeedback = -1
        input = ""
        open(Page.PRACTICE)
    }
    fun toAtlas() {
        clock.pause()
        submitted = -1
        input = ""
        open(if (profile.placed) Page.ATLAS else Page.INTRO)
    }
    fun chooseChallenge() {
        if (profile.path.practiced) open(Page.CHALLENGE) else startPractice()
    }
    fun clearAnswer() {
        input = ""
        submitted = -1
        submittedMs = 0L
        carriedMs = 0L
        displayMs = 0L
        clock.start()
    }
    fun start(difficulty: Difficulty) {
        if (!profile.path.practiced || difficulty == Difficulty.MASTER && profile.path.chapter == 0) return
        difficultySlot = difficulty.ordinal
        val path = profile.path
        battleStage = path.chapter
        battleWave = path.expedition
        battleBand = if (path.endless) maxOf(path.skill.average().toInt() / 12, path.expedition.coerceAtMost(25) / 2)
            else path.skill[path.currentTopic.ordinal] / 12
        val foe = if (path.endless) Encounter.ARCHIVE else path.currentTopic.boss
        battleHp = foe.maxHp + if (path.endless) 3 * path.expedition.coerceAtMost(16) else 0
        seed = Random.nextInt()
        turn = 0
        hp = PLAYER_MAX_HP
        bossHp = battleHp
        streak = 0
        gained = 0
        earnedShards = 0
        lastDamage = 0
        clearAnswer()
        open(Page.BATTLE)
    }
    fun submit(value: Int?) {
        if (page != Page.BATTLE || submitted != -1 || duel.isOver) return
        val elapsed = carriedMs + clock.pause()
        val expired = duel.limitMs > 0 && elapsed >= duel.limitMs
        if (value == null && !expired) return
        submittedMs = elapsed
        submitted = if (expired) -2 else value ?: return
    }
    fun advance() {
        val shot = hit ?: return
        val next = shot.next
        hp = next.hp
        bossHp = next.bossHp
        turn = next.turn
        streak = next.streak
        lastDamage = shot.dealt
        clearAnswer()
        var update = profile
        duel.lessonTopic()?.let { update = update.copy(path = update.path.record(it, shot.correct, battleBand + duel.difficulty.ordinal)) }
        if (next.isOver && next.bossHp == 0) {
            val won = update.copy(path = update.path.completeBoss()).award(duel.enemy.baseXp * duel.difficulty.reward / 100)
            gained = won.career.xp - update.career.xp
            earnedShards = minOf(duel.difficulty.victoryShards(), MAX_SHARDS - update.shards)
            update = won.copy(shards = update.shards + earnedShards)
        }
        save(update)
        if (next.isOver) open(Page.RESULT)
    }

    DisposableEffect(clock) {
        val observer = LifecycleEventObserver { _, event ->
            if (pageIndex == Page.BATTLE.ordinal && submitted == -1) {
                if (event == Lifecycle.Event.ON_PAUSE) carriedMs += clock.pause()
                if (event == Lifecycle.Event.ON_RESUME) clock.start()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(page, turn, submitted) {
        if (page == Page.BATTLE && submitted == -1) {
            while (true) {
                displayMs = carriedMs + clock.elapsed()
                if (duel.limitMs > 0 && displayMs >= duel.limitMs) {
                    submit(null)
                    break
                }
                delay(65)
            }
        }
    }
    LaunchedEffect(page, turn, submitted) {
        flash.snapTo(0f)
        if (page == Page.BATTLE && submitted != -1) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(405))
            if (hit?.correct == true && !hit.next.isOver) {
                delay(430)
                advance()
            }
        }
    }

    BackHandler(page != Page.ATLAS && page != Page.INTRO) { toAtlas() }
    MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Night, onBackground = Ink)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B233A), Night, Color(0xFF0D0E17))))) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                val width = Modifier.widthIn(max = 510.dp).fillMaxWidth()
                val digit: (String) -> Unit = { if (input.length < 5) input += it }
                val erase: () -> Unit = { input = input.dropLast(1) }
                when (page) {
                    Page.INTRO -> PlacementStart(width) {
                        self = it.ordinal; input = ""; diagnostics = ""; open(Page.PLACEMENT)
                    }
                    Page.PLACEMENT -> {
                        val index = diagnostics.length.coerceAtMost(PLACEMENT_SIZE - 1)
                        TaskScreen(width, stringResource(R.string.placement_task), stringResource(R.string.placement_no_penalty),
                            diagnosticQuestion(index, SelfLevel.entries[self]), input, index, PLACEMENT_SIZE,
                            null, digit, erase, { input.toIntOrNull()?.let { acceptPlacement(it) } }, { acceptPlacement(null) }, {})
                    }
                    Page.PLACED -> PlacementResult(width, profile.path, ::startPractice, ::toAtlas)
                    Page.ATLAS -> Atlas(width, profile.career, profile.gear, profile.path, profile.shards, ::startPractice, ::chooseChallenge, { open(Page.ARMORY) })
                    Page.ARMORY -> Armory(width, profile.career, profile.gear, profile.shards, ::toAtlas,
                        equip = { save(profile.copy(gear = profile.gear.equip(it, profile.career.level))) },
                        forge = { slot ->
                            val (gear, shards) = profile.gear.forge(slot, profile.shards)
                            if (shards != profile.shards) save(profile.copy(gear = gear, shards = shards))
                        })
                    Page.PRACTICE -> {
                        val topic = profile.path.practiceTopic(drillIndex)
                        val band = profile.path.skill[topic.ordinal] / 12
                        val problem = studyProblem(topic, band, drillSeed, drillIndex)
                        TaskScreen(width, topic.label(), topic.lessonHint(), problem, input, drillIndex,
                            PRACTICE_SIZE, if (drillFeedback == -1) null else drillFeedback == 1, digit, erase,
                            { input.toIntOrNull()?.let { drillFeedback = if (it == problem.result) 1 else 0 } }) {
                            val correct = drillFeedback == 1
                            if (correct) drillPassed++
                            val progress = profile.path.record(topic, correct, band)
                            if (drillIndex + 1 == PRACTICE_SIZE) {
                                save(profile.copy(path = if (drillPassed >= 2) progress.completePractice() else progress).award(drillPassed * 2))
                                open(Page.PRACTICE_REPORT)
                            } else {
                                save(profile.copy(path = progress))
                                drillIndex++; drillFeedback = -1; input = ""
                            }
                        }
                    }
                    Page.PRACTICE_REPORT -> PracticeReport(width, profile.path, drillPassed, ::chooseChallenge, ::startPractice, ::toAtlas)
                    Page.CHALLENGE -> ChallengeSelect(width, profile.path, ::toAtlas, ::start)
                    Page.RESULT -> Results(width, duel, profile.career, gained, earnedShards, profile.path,
                        toCamp = { if (duel.bossHp == 0) startPractice() else toAtlas() }, again = ::chooseChallenge,
                        forge = { open(Page.ARMORY) })
                    Page.BATTLE -> Battle(width, duel, current, hit, { flash.value }, input, displayMs, lastDamage,
                        { if (submitted == -1) digit(it) }, { if (submitted == -1) erase() },
                        { input.toIntOrNull()?.let { submit(it) } }, ::advance, ::toAtlas)
                }
            }
        }
    }
}