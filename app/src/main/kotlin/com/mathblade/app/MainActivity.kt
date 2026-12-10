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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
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

private data class CareerState(val career: Career, val gear: Loadout, val difficulty: Difficulty, val enemy: Encounter) {
    companion object {
        fun read(prefs: SharedPreferences): CareerState {
            val career = Career(prefs.getInt("xp", 0).coerceIn(0, 999_999), prefs.getInt("cleared", 0).coerceIn(0, 3))
            val gear = Slot.entries.fold(Loadout()) { set, slot ->
                val part = Gear.entries.firstOrNull { it.name == prefs.getString(slot.name, "") && it.slot == slot }
                if (part != null) set.equip(part, career.level) else set
            }
            return CareerState(
                career, gear,
                Difficulty.entries.firstOrNull { it.name == prefs.getString("difficulty", "") } ?: Difficulty.RUNE,
                Encounter.entries.firstOrNull { it.name == prefs.getString("enemy", "") && career.canFight(it) } ?: Encounter.WATCHER
            )
        }
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit().putInt("xp", career.xp).putInt("cleared", career.cleared)
            .putString("difficulty", difficulty.name).putString("enemy", enemy.name).apply {
                for (slot in Slot.entries) putString(slot.name, gear[slot].name)
            }.apply()
    }
}

/** Counts only foreground play and samples the same monotonic clock at submit and on tick. */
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
    var profile by remember { mutableStateOf(CareerState.read(prefs)) }
    var screen by rememberSaveable { mutableIntStateOf(0) } // camp, fight, result, gear
    var seed by rememberSaveable { mutableIntStateOf(0) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var hp by rememberSaveable { mutableIntStateOf(PLAYER_MAX_HP) }
    var bossHp by rememberSaveable { mutableIntStateOf(Encounter.WATCHER.maxHp) }
    var streak by rememberSaveable { mutableIntStateOf(0) }
    var typed by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableIntStateOf(-1) }
    var submittedMs by rememberSaveable { mutableLongStateOf(0L) }
    var carriedMs by rememberSaveable { mutableLongStateOf(0L) }
    var displayMs by remember { mutableLongStateOf(0L) }
    var gained by rememberSaveable { mutableIntStateOf(0) }
    var lastDamage by rememberSaveable { mutableIntStateOf(0) }

    val duel = Duel(seed, profile.difficulty, profile.enemy, profile.gear, turn, hp, bossHp, streak)
    val hit = if (screen == 1 && submitted != -1) duel.answer(submitted.takeIf { it >= 0 }, submittedMs) else null
    val current = hit?.next ?: duel
    val flash = remember { Animatable(0f) }
    val clock = remember(lifecycle) { TurnClock(lifecycle) }
    fun save(update: CareerState) {
        profile = update
        update.save(prefs)
    }
    fun clearAnswer() {
        typed = ""
        submitted = -1
        submittedMs = 0L
        carriedMs = 0L
        displayMs = 0L
        clock.start()
    }
    fun toCamp() {
        clock.pause()
        submitted = -1
        screen = 0
    }
    fun start() {
        seed = Random.nextInt()
        turn = 0
        hp = PLAYER_MAX_HP
        bossHp = profile.enemy.maxHp
        streak = 0
        gained = 0
        lastDamage = 0
        clearAnswer()
        screen = 1
    }
    fun submit(value: Int?) {
        if (screen != 1 || submitted != -1 || duel.isOver) return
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
        if (next.isOver) {
            if (next.bossHp == 0) {
                val new = profile.career.complete(profile.enemy, profile.difficulty)
                gained = new.xp - profile.career.xp
                save(profile.copy(career = new))
            }
            screen = 2
        }
    }

    DisposableEffect(clock) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (screen == 1 && submitted == -1) {
                if (event == Lifecycle.Event.ON_PAUSE) carriedMs += clock.pause()
                if (event == Lifecycle.Event.ON_RESUME) clock.start()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(screen, turn, submitted) {
        if (screen == 1 && submitted == -1) {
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
    LaunchedEffect(screen, turn, submitted) {
        flash.snapTo(0f)
        if (screen == 1 && submitted != -1) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(340))
            if (hit?.correct == true && !hit.next.isOver) {
                delay(360)
                advance()
            }
        }
    }

    BackHandler(screen != 0) { toCamp() }
    MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Night, onBackground = Ink)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151D30), Night, Color(0xFF0D0E17))))) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                val width = Modifier.widthIn(max = 510.dp).fillMaxWidth()
                when (screen) {
                    0 -> Camp(width, profile.career, profile.gear, profile.difficulty, profile.enemy,
                        onDifficulty = { save(profile.copy(difficulty = it)) },
                        onEnemy = { if (profile.career.canFight(it)) save(profile.copy(enemy = it)) },
                        onGear = { screen = 3 }, onFight = ::start)
                    2 -> Results(width, duel, profile.career, gained, ::toCamp, ::start)
                    3 -> Armory(width, profile.career, profile.gear, onBack = ::toCamp,
                        equip = { save(profile.copy(gear = profile.gear.equip(it, profile.career.level))) })
                    else -> Battle(width, duel, current, hit, { flash.value }, typed, displayMs, lastDamage,
                        digit = { if (submitted == -1 && typed.length < 3) typed += it },
                        erase = { if (submitted == -1) typed = typed.dropLast(1) },
                        submit = { typed.toIntOrNull()?.let { submit(it) } }, advance = ::advance, toCamp = ::toCamp)
                }
            }
        }
    }
}