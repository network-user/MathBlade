package com.mathblade.app
import com.mathblade.R

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mathblade.core.AdaptiveDifficulty
import com.mathblade.core.ALL_OPERATIONS
import com.mathblade.core.BattleState
import com.mathblade.core.BossBattle
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.DamageBreakdown
import com.mathblade.core.Difficulty
import com.mathblade.core.Economy
import com.mathblade.core.EnemyIntent
import com.mathblade.core.Equipment
import com.mathblade.core.Forge
import com.mathblade.core.ForgeAttempt
import com.mathblade.core.ForgeResult
import com.mathblade.core.AnswerMode
import com.mathblade.core.Challenge
import com.mathblade.core.ChallengeRng
import com.mathblade.core.ChoiceOption
import com.mathblade.core.GameEvent
import com.mathblade.core.GameEventBus
import com.mathblade.core.HeatLevel
import com.mathblade.core.HeatState
import com.mathblade.core.MathProblem
import com.mathblade.core.MonsterDef
import com.mathblade.core.Operation
import com.mathblade.core.ProblemGenerator
import com.mathblade.core.RegionDef
import com.mathblade.core.Reward
import com.mathblade.core.RunRecord
import com.mathblade.core.SaveData
import com.mathblade.core.StreakBonus
import com.mathblade.core.StrikeAction
import com.mathblade.core.TrainingFromConfig
import com.mathblade.core.WeeklyTournamentState
import com.mathblade.core.World
import com.mathblade.core.bossPhasesFromConfig
import com.mathblade.core.checkAnswer
import com.mathblade.core.checkRemainderAnswer
import com.mathblade.core.counterDamage
import com.mathblade.core.dailyChallengeScore
import com.mathblade.core.dailySeed
import com.mathblade.core.deserialize
import com.mathblade.core.feedbackTier
import com.mathblade.core.generateAdaptiveList
import com.mathblade.core.generateValidatedChallenge
import com.mathblade.core.QUICK_SPEED
import com.mathblade.core.hitStopMs
import com.mathblade.core.parseAnswer
import com.mathblade.core.pickDailyErrands
import com.mathblade.core.rollIntent
import com.mathblade.core.serialize
import com.mathblade.core.todayInMoscow
import com.mathblade.core.worldFromConfig
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

private val Context.dataStore by preferencesDataStore(name = "mathblade")

private val KEY_SAVE_JSON = stringPreferencesKey("save_json")
private val KEY_VERSION = intPreferencesKey("version")
private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
private val KEY_DAILY_BEST = stringPreferencesKey("daily_best_json")
private val KEY_OWNED_ARMORS = stringPreferencesKey("owned_armors")
private val KEY_OWNED_AMULETS = stringPreferencesKey("owned_amulets")

sealed interface BattleFeedback {
    data class Correct(val breakdown: DamageBreakdown) : BattleFeedback
    data object Wrong : BattleFeedback
}

data class FallenInfo(
    val monsterId: String,
    val gold: Int,
    val xp: Int,
    val isBoss: Boolean
)

data class BattleSnapshot(
    val regionId: Int,
    val monsterIndex: Int,
    val monsterTotal: Int,
    val monster: MonsterDef,
    val isBoss: Boolean,
    val monsterHp: Int,
    val monsterMaxHp: Int,
    val lives: Int,
    val maxLives: Int,
    val phase: Int,
    val phaseBannerPhase: Int?,
    val problem: MathProblem?,
    val answerMode: AnswerMode,
    val answerOptions: List<ChoiceOption>,
    val targetStepIndex: Int,
    val feedback: BattleFeedback?,
    val fallen: FallenInfo?,
    val hintUsed: Boolean,
    val hintDigit: Int?,
    val animation: CombatAnimationState,
    val runDamage: Long,
    val strikeDifficulty: Difficulty,
    val strikeOperation: Operation,
    val feedbackEpoch: Int = 0,
    val hitStopMs: Long = 0L,
    val enemyIntent: EnemyIntent = EnemyIntent.NORMAL,
    val heat: HeatLevel = HeatLevel.NONE,
    val combo: Int = 0,
    val action: StrikeAction = StrikeAction.STRIKE
)

sealed interface RunResult {
    data class Death(val runDamage: Long, val runGold: Int, val runXp: Int) : RunResult
    data class Victory(
        val regionId: Int,
        val runDamage: Long,
        val runGold: Int,
        val runXp: Int,
        val nextRegionId: Int?
    ) : RunResult
}

data class ForgeUiState(
    val swordId: String,
    val attempt: ForgeAttempt,
    val problem: MathProblem?,
    val price: Int,
    val lastCorrect: Boolean?,
    val finished: ForgeResult
)

data class DailyUiState(
    val index: Int,
    val problem: MathProblem?,
    val score: Int,
    val correctCount: Int,
    val finished: Boolean,
    val difficulty: com.mathblade.core.Difficulty
)

/** Множитель урона приёма: тот же, что в resolveStrike из :core. */
private const val FINISHER_MULTIPLIER = 1.5

/** Дополнительный множитель приёма по врагу, открытому для добивания. */
private const val OPEN_MULTIPLIER = 1.25

/**
 * Single ViewModel for the game. PvE consumes the assets world config
 * (regions, boss phases, rewards) with :core fallbacks; consecutive
 * correct answers heat up battle strikes via StreakBonus (the daily
 * challenge stays neutral by spec); training thresholds come from the
 * balance config; best stars per region persist in the save (v2).
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val dataStore = application.dataStore
    private val rng = Random.Default

    private val eventBus = GameEventBus()
    private val _recentEvents = MutableStateFlow<List<GameEvent>>(emptyList())
    val recentEvents: StateFlow<List<GameEvent>> = _recentEvents.asStateFlow()
    private val settingsRepository = SettingsRepository(application)
    val settings: StateFlow<GameSettingsState> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, GameSettingsState())
    val sfx = SfxEngine()
    private val audio = GameAudio()

    private val _appConfig = MutableStateFlow<AppConfig.Loaded?>(null)
    val appConfig: StateFlow<AppConfig.Loaded?> = _appConfig.asStateFlow()
    private val _regionsInPlay = MutableStateFlow<List<RegionDef>>(World.regions)
    val regionsInPlay: StateFlow<List<RegionDef>> = _regionsInPlay.asStateFlow()

    private val _save = MutableStateFlow(SaveData())
    val save: StateFlow<SaveData> = _save.asStateFlow()
    private val _saveLoaded = MutableStateFlow(false)
    val saveLoaded: StateFlow<Boolean> = _saveLoaded.asStateFlow()
    private val _saveCorrupted = MutableStateFlow(false)
    val saveCorrupted: StateFlow<Boolean> = _saveCorrupted.asStateFlow()

    private val _haptics = MutableStateFlow(true)
    val hapticsEnabled: StateFlow<Boolean> = _haptics.asStateFlow()

    private val _dailyBest = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    val dailyBest: StateFlow<List<Pair<String, Int>>> = _dailyBest.asStateFlow()

    private val _ownedArmors = MutableStateFlow(setOf("canvas"))
    val ownedArmors: StateFlow<Set<String>> = _ownedArmors.asStateFlow()
    private val _ownedAmulets = MutableStateFlow(emptySet<String>())
    val ownedAmulets: StateFlow<Set<String>> = _ownedAmulets.asStateFlow()

    private val _battle = MutableStateFlow<BattleSnapshot?>(null)
    val battle: StateFlow<BattleSnapshot?> = _battle.asStateFlow()
    private val _runResult = MutableStateFlow<RunResult?>(null)
    val runResult: StateFlow<RunResult?> = _runResult.asStateFlow()
    private val _lastRunStars = MutableStateFlow<Int?>(null)
    val lastRunStars: StateFlow<Int?> = _lastRunStars.asStateFlow()

    private val _forge = MutableStateFlow<ForgeUiState?>(null)
    val forge: StateFlow<ForgeUiState?> = _forge.asStateFlow()
    private val _daily = MutableStateFlow<DailyUiState?>(null)
    val daily: StateFlow<DailyUiState?> = _daily.asStateFlow()

    private val _notice = MutableStateFlow<Int?>(null)
    val notice: StateFlow<Int?> = _notice.asStateFlow()
    fun consumeNotice() { _notice.value = null }

    private var battleState: BattleState? = null
    private var bossBattle: BossBattle? = null
    private var queue: List<MonsterDef> = emptyList()
    private var battleRegion: RegionDef? = null
    private var monsterIndex = 0
    private var currentProblem: MathProblem? = null
    private var currentChallenge: Challenge? = null
    private var strikeDifficulty: Difficulty = Difficulty.EASY
    private var strikeOperation: Operation = Operation.ADD
    private var problemShownAtMs = 0L
    private var feedback: BattleFeedback? = null
    private var fallen: FallenInfo? = null
    private var hintUsed = false
    private var hintDigit: Int? = null
    private var phaseBannerPhase: Int? = null
    private var runDamage = 0L
    private var runGold = 0
    private var runXp = 0
    private var runWrong = 0
    private var livesCarried = 3
    private var battleGen = 0
    private var feedbackEpoch = 0
    private var pendingHitStopMs = 0L

    // Тактический слой боя: телеграф врага, перегрев и заряды приёма.
    private var enemyIntent: EnemyIntent = EnemyIntent.NORMAL
    private var heat: HeatState = HeatState.CALM
    private var combo: Int = 0
    private var turn: Int = 0
    private var strikeAction: StrikeAction = StrikeAction.STRIKE
    private var pendingDifficulty: Difficulty = Difficulty.EASY

    private var dailyProblems: List<MathProblem> = emptyList()
    private var dailyShownAtMs = 0L
    private val dailyStats = HashMap<String, Pair<Int, Int>>()

    init {
        eventBus.subscribe { event ->
            _recentEvents.value = (_recentEvents.value + event).takeLast(16)
        }
        viewModelScope.launch {
            val prefs = dataStore.data.first()
            _haptics.value = prefs[KEY_HAPTICS] ?: true
            _dailyBest.value = parseDailyBest(prefs[KEY_DAILY_BEST])
            _ownedArmors.value = parseCsv(prefs[KEY_OWNED_ARMORS]).ifEmpty { setOf("canvas") }
            _ownedAmulets.value = parseCsv(prefs[KEY_OWNED_AMULETS])
            val json = prefs[KEY_SAVE_JSON]
            if (json == null) {
                _save.value = SaveData()
            } else {
                val result = deserialize(json)
                val versionOk = prefs[KEY_VERSION]?.let { it in 1..SaveData.CURRENT_VERSION } ?: true
                if (result.wasReset || !versionOk) {
                    _saveCorrupted.value = true
                }
                _save.value = result.save
                if (result.migrated) {
                    persistSave(result.save)
                }
            }
            _saveLoaded.value = true
            val config = AppConfig.load(application)
            _appConfig.value = config
            config.world?.let { wc ->
                _regionsInPlay.value = worldFromConfig(wc)
            }
        }
    }

    override fun onCleared() {
        sfx.release()
        audio.release()
        super.onCleared()
    }

    private fun dailyReward(): Reward =
        _appConfig.value?.rewards?.let { Reward(it.dailyGold, it.dailyXp) } ?: Economy.dailyReward

    private fun recordChestGold(): Int =
        _appConfig.value?.rewards?.recordChestGold ?: Economy.recordChestReward.gold

    private fun updateSave(transform: (SaveData) -> SaveData) {
        var next = transform(_save.value)
        if (next.gold >= 500 && "treasurer_500" !in next.completedQuests) {
            next = next.copy(completedQuests = next.completedQuests + "treasurer_500")
        }
        _save.value = next
        persistSave(next)
    }

    private fun persistSave(save: SaveData) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_SAVE_JSON] = serialize(save)
                prefs[KEY_VERSION] = SaveData.CURRENT_VERSION
            }
        }
    }

    private fun persistMeta() {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_DAILY_BEST] = formatDailyBest(_dailyBest.value)
                prefs[KEY_OWNED_ARMORS] = _ownedArmors.value.joinToString(",")
                prefs[KEY_OWNED_AMULETS] = _ownedAmulets.value.joinToString(",")
                prefs[KEY_HAPTICS] = _haptics.value
            }
        }
    }

    fun setHaptics(enabled: Boolean) {
        _haptics.value = enabled
        persistMeta()
    }

    fun setMusic(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setMusic(enabled) }

    fun setSfx(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setSfx(enabled) }

    fun setHapticsSetting(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setHaptics(enabled) }

    fun setCameraShake(enabled: Boolean) =
        viewModelScope.launch { settingsRepository.setCameraShake(enabled) }

    fun setEffectsQuality(quality: EffectsQuality) =
        viewModelScope.launch { settingsRepository.setEffectsQuality(quality) }

    fun setLanguage(language: AppLanguage) =
        viewModelScope.launch { settingsRepository.setLanguage(language) }

    fun resetSave() {
        battleGen++
        battleState = null
        bossBattle = null
        _battle.value = null
        _runResult.value = null
        _forge.value = null
        _daily.value = null
        _dailyBest.value = emptyList()
        _ownedArmors.value = setOf("canvas")
        _ownedAmulets.value = emptySet()
        _recentEvents.value = emptyList()
        _saveCorrupted.value = false
        _save.value = SaveData()
        viewModelScope.launch {
            dataStore.edit { it.clear() }
            persistSave(SaveData())
            ArenaPrefs(getApplication<Application>()).reset()
        }
    }

    fun resetCorruptedSave() = resetSave()

    fun equippedSword() = Equipment.swordById(_save.value.equippedSword) ?: Equipment.swords.first()
    fun equippedArmor() = Equipment.armorById(_save.value.armorId) ?: Equipment.armors.first()
    fun isSwordOwned(swordId: String): Boolean {
        val sword = Equipment.swordById(swordId) ?: return false
        return sword.regionObtained <= _save.value.unlockedRegion
    }

    fun isQuestCompleted(questId: String): Boolean {
        if (questId.startsWith("main_region_")) {
            val region = questId.removePrefix("main_region_").toIntOrNull() ?: return false
            return _save.value.unlockedRegion > region || questId in _save.value.completedQuests
        }
        return questId in _save.value.completedQuests
    }

    fun currentQuestId(): String? {
        val save = _save.value
        if (save.unlockedRegion <= 5) {
            val mainId = "main_region_${save.unlockedRegion}"
            if (!isQuestCompleted(mainId)) return mainId
        }
        return com.mathblade.core.Quests.sideQuests
            .firstOrNull { !isQuestCompleted(it.id) }?.id
    }

    fun regionCleared(regionId: Int): Boolean = _save.value.unlockedRegion > regionId

    fun currentWeekId(): String {
        val date = LocalDate.now(ZoneId.of("Europe/Moscow"))
        val fields = WeekFields.ISO
        val year = date.get(fields.weekBasedYear())
        val week = date.get(fields.weekOfWeekBasedYear())
        return "%04d-W%02d".format(year, week)
    }

    fun errandsToday(): List<String> = pickDailyErrands(dailySeed(todayInMoscow()))

    fun startBattle(regionId: Int) {
        val region = _regionsInPlay.value.firstOrNull { it.id == regionId }
            ?: World.regionById(regionId)
            ?: return
        if (regionId > _save.value.unlockedRegion) return
        battleRegion = region
        queue = region.monsters + region.boss
        monsterIndex = 0
        runDamage = 0L
        runGold = 0
        runXp = 0
        runWrong = 0
        livesCarried = equippedArmor().maxLives
        battleGen++
        _runResult.value = null
        _lastRunStars.value = null
        _recentEvents.value = emptyList()
        startMonster(0)
    }

    private fun startMonster(index: Int) {
        val region = battleRegion ?: return
        val monster = queue.getOrNull(index) ?: return
        monsterIndex = index
        val sword = equippedSword()
        val level = _save.value.forgeLevels[sword.id] ?: 0
        fallen = null
        feedback = null
        hintUsed = false
        hintDigit = null
        if (monster.isBoss) {
            val phases = _appConfig.value?.world
                ?.let { bossPhasesFromConfig(monster.id, it) }
                ?: World.bossPhases(monster.id)
            battleState = null
            bossBattle = BossBattle(
                boss = monster,
                maxLives = equippedArmor().maxLives,
                initialLives = livesCarried,
                phases = phases,
                swordMultiplier = sword.effectiveMultiplier(level),
                speedCap = sword.effectiveSpeedCap(),
                preciseBonus = sword.preciseBonus,
                eventSink = { eventBus.post(it) }
            )
        } else {
            bossBattle = null
            battleState = BattleState(
                maxLives = equippedArmor().maxLives,
                monsterHp = monster.hp,
                difficulty = region.difficulty,
                swordMultiplier = sword.effectiveMultiplier(level),
                speedCap = sword.effectiveSpeedCap(),
                preciseBonus = sword.preciseBonus,
                initialLives = livesCarried,
                eventSink = { eventBus.post(it) }
            )
        }
        strikeOperation = monster.operation
        strikeDifficulty = region.difficulty
        pendingDifficulty = region.difficulty
        strikeAction = StrikeAction.STRIKE
        enemyIntent = EnemyIntent.NORMAL
        heat = HeatState.CALM
        combo = 0
        turn = 0
        currentProblem = null
        currentChallenge = null
        emitBattle()
    }

    fun selectStrike(difficulty: Difficulty, operation: Operation) {
        if (currentProblem != null || fallen != null) return
        strikeDifficulty = difficulty
        strikeOperation = operation
        emitBattle()
    }

    /** Выбор действия до замаха: удар, блок или приём за два заряда комбо. */
    fun selectAction(action: StrikeAction) {
        if (currentProblem != null || fallen != null) return
        if (action == StrikeAction.FINISHER && combo < 2) return
        strikeAction = action
        emitBattle()
    }

    /**
     * Блок решается примером на ступень легче, приём — на ступень тяжелее.
     * Сложность фиксируется в момент замаха, чтобы пример и расчёт урона
     * брали одну и ту же ступень.
     */
    private fun actionDifficulty(base: Difficulty, action: StrikeAction): Difficulty = when (action) {
        StrikeAction.GUARD -> when (base) {
            Difficulty.HARD -> Difficulty.MEDIUM
            Difficulty.MEDIUM -> Difficulty.EASY
            Difficulty.EASY -> Difficulty.EASY
        }
        StrikeAction.FINISHER -> when (base) {
            Difficulty.EASY -> Difficulty.MEDIUM
            Difficulty.MEDIUM -> Difficulty.HARD
            Difficulty.HARD -> Difficulty.HARD
        }
        StrikeAction.STRIKE -> base
    }

    fun launchStrike() {
        if (currentProblem != null || fallen != null) return
        if (battleRegion == null) return
        if (strikeAction == StrikeAction.FINISHER && combo < 2) {
            strikeAction = StrikeAction.STRIKE
        }
        val difficulty = actionDifficulty(strikeDifficulty, strikeAction)
        pendingDifficulty = difficulty
        val challenge = generateValidatedChallenge(
            difficulty,
            listOf(strikeOperation),
            ChallengeRng(rng.nextLong())
        )
        currentChallenge = challenge
        currentProblem = challenge.problem
        problemShownAtMs = SystemClock.elapsedRealtime()
        feedback = null
        hintDigit = null
        emitBattle()
    }

    fun cancelStrike() {
        if (currentProblem == null || feedback != null || fallen != null) return
        currentProblem = null
        currentChallenge = null
        emitBattle()
    }

    /** Answer for CHOICE / STEP modes: validate against the challenge target. */
    fun submitAlternativeAnswer(value: Int): Boolean {
        val challenge = currentChallenge ?: return false
        val problem = currentProblem ?: return false
        if (feedback != null || fallen != null) return false
        val target = if (challenge.answerMode == AnswerMode.STEP &&
            challenge.targetStepIndex in challenge.steps.indices
        ) {
            challenge.steps[challenge.targetStepIndex].expression
                .substringAfterLast('=').trim().toIntOrNull() ?: return false
        } else {
            problem.answer
        }
        val correct = value == target
        resolveAnswer(problem, correct)
        return correct
    }

    fun submitBattleAnswer(answerText: String?, quotientText: String?, remainderText: String?): Boolean {
        val problem = currentProblem ?: return false
        if (fallen != null) return false
        val correct: Boolean = if (problem.operation == Operation.REMAINDER) {
            val q = parseAnswer(quotientText) ?: return false
            val r = parseAnswer(remainderText) ?: return false
            checkRemainderAnswer(problem, q, r)
        } else {
            val a = parseAnswer(answerText) ?: return false
            checkAnswer(problem, a)
        }
        resolveAnswer(problem, correct)
        return true
    }

    /** Быстрый ответ: скорость не ниже порога QUICK_SPEED из :core. */
    private fun isQuickAnswer(difficulty: Difficulty, elapsedMs: Long): Boolean {
        val cap = equippedSword().effectiveSpeedCap()
        val speed = if (elapsedMs <= 0L) cap else difficulty.normSeconds * 1000.0 / elapsedMs
        return speed.coerceIn(0.6, cap) >= QUICK_SPEED
    }

    /** Блок урона не наносит: он гасит телеграф и сохраняет сердце. */
    private fun guardBreakdown(): DamageBreakdown = DamageBreakdown(
        base = 0,
        speedMultiplier = 1.0,
        swordMultiplier = 1.0,
        typeBonus = 1.0,
        preciseBonus = 0,
        total = 0,
        breakdownText = "0"
    )

    /**
     * Один ход боя с учётом действия, телеграфа врага и перегрева.
     *
     * Урон обычного удара считают [BattleState] и [BossBattle] — тактический
     * множитель передаётся им как дополнительный бонус типа, поэтому фазы
     * боссов и формулы :core остаются прежними. Блок не наносит урона,
     * приём стоит два заряда комбо, тяжёлый телеграф снимает два сердца.
     */
    private fun resolveAnswer(problem: MathProblem, correct: Boolean) {
        phaseBannerPhase = null
        val elapsed = SystemClock.elapsedRealtime() - problemShownAtMs
        val normMultiplier = Equipment.amuletTimeNormMultiplier(_save.value.amuletId)
        val effectiveElapsed = (elapsed / normMultiplier).toLong().coerceAtLeast(1L)
        val difficulty = pendingDifficulty
        val action = strikeAction
        val intent = enemyIntent
        val heatBefore = heat
        val quick = isQuickAnswer(difficulty, effectiveElapsed)

        if (correct) {
            val boss = bossBattle
            val previousPhase = boss?.phase ?: 1
            val sword = equippedSword()
            val streakBonus = StreakBonus.bonus(_save.value.currentStreak)
            val schoolBonus = problem.operation.damageCoefficient() *
                sword.typeBonusFor(problem.operation) * streakBonus
            val actionMultiplier = if (action == StrikeAction.FINISHER) FINISHER_MULTIPLIER else 1.0
            val openBonus = if (action == StrikeAction.FINISHER && intent.opensForFinisher) {
                OPEN_MULTIPLIER
            } else {
                1.0
            }
            val tacticBonus = heatBefore.level.multiplier * actionMultiplier * openBonus *
                intent.damageTakenMultiplier

            val breakdown = if (action == StrikeAction.GUARD) {
                guardBreakdown()
            } else {
                val combined = schoolBonus * tacticBonus
                battleState?.answerCorrect(problem, effectiveElapsed, combined, difficulty)
                    ?: boss?.answerCorrect(problem, effectiveElapsed, combined, difficulty)
                    ?: return
            }

            runDamage += breakdown.total
            updateSave {
                val opId = problem.operation.id
                it.copy(
                    totalDamage = it.totalDamage + breakdown.total,
                    totalSolved = it.totalSolved + 1,
                    totalCorrect = it.totalCorrect + 1,
                    currentStreak = it.currentStreak + 1,
                    bestStreak = maxOf(it.bestStreak, it.currentStreak + 1),
                    attemptsByOp = it.attemptsByOp + (opId to ((it.attemptsByOp[opId] ?: 0) + 1)),
                    correctByOp = it.correctByOp + (opId to ((it.correctByOp[opId] ?: 0) + 1))
                )
            }
            if (boss != null && boss.phase > previousPhase) {
                phaseBannerPhase = boss.phase
                audio.playPhase(settings.value.sfxEnabled)
            }
            heat = heatBefore.register(quick)
            val cost = if (action == StrikeAction.FINISHER) 2 else 0
            combo = (combo - cost + 1).coerceIn(0, 4)
            feedback = BattleFeedback.Correct(breakdown)
            registerFeedback(breakdown)
            val strength = maxOf(0.2f, minOf(1f, breakdown.total.toFloat() / 60f))
            audio.playHit(settings.value.sfxEnabled, strength)
            vibrateCorrect()
        } else {
            val lost = counterDamage(intent, action)
            repeat(lost) {
                val state = battleState
                if (state != null) state.answerWrong() else bossBattle?.answerWrong()
            }
            runWrong++
            updateSave {
                val opId = problem.operation.id
                it.copy(
                    totalSolved = it.totalSolved + 1,
                    currentStreak = 0,
                    attemptsByOp = it.attemptsByOp + (opId to ((it.attemptsByOp[opId] ?: 0) + 1))
                )
            }
            heat = heatBefore.register(false)
            combo = 0
            feedback = BattleFeedback.Wrong
            registerFeedback(null)
            vibrateWrong()
        }

        turn += 1
        enemyIntent = rollIntent(rng, turn, bossBattle != null, intent)
        emitBattle()
        val gen = battleGen
        viewModelScope.launch {
            delay(700)
            if (gen != battleGen) return@launch
            advanceAfterFeedback()
        }
    }

    private fun advanceAfterFeedback() {
        pendingHitStopMs = 0L
        val dead = battleState?.isEnemyDead == true || bossBattle?.isEnemyDead == true
        val over = battleState?.isRunOver == true || bossBattle?.isRunOver == true
        if (over) {
            endRun()
            return
        }
        if (dead) {
            val monster = queue.getOrNull(monsterIndex) ?: return
            val gold = Economy.goldForMonster(monster)
            val xp = Economy.xpForMonster(monster)
            runGold += gold
            runXp += xp
            livesCarried = battleState?.lives ?: bossBattle?.lives ?: livesCarried
            updateSave { it.copy(gold = it.gold + gold, xp = it.xp + xp) }
            if (monster.isBoss) {
                finishVictory()
            } else {
                fallen = FallenInfo(monster.id, gold, xp, false)
                currentProblem = null
                currentChallenge = null
                emitBattle()
            }
            return
        }
        currentProblem = null
        currentChallenge = null
        feedback = null
        emitBattle()
    }

    fun continueAfterFallen() {
        fallen = null
        startMonster(monsterIndex + 1)
    }

    fun leaveBattle() {
        battleGen++
        battleState = null
        bossBattle = null
        _battle.value = null
        _recentEvents.value = emptyList()
    }

    fun useHint(): Boolean {
        val problem = currentProblem ?: return false
        if (!_save.value.amuletId.let { Equipment.amuletRevealsLastDigit(it) }) return false
        if (hintUsed || fallen != null) return false
        hintUsed = true
        hintDigit = ((problem.answer % 10) + 10) % 10
        emitBattle()
        return true
    }

    private fun endRun() {
        audio.playDefeat(settings.value.sfxEnabled)
        val regionId = battleRegion?.id ?: 1
        addRunRecord(runDamage, regionId)
        _runResult.value = RunResult.Death(runDamage, runGold, runXp)
        battleGen++
        battleState = null
        bossBattle = null
        _battle.value = null
    }

    private fun finishVictory() {
        audio.playVictory(settings.value.sfxEnabled)
        val regionId = battleRegion?.id ?: 1
        val nextRegion = if (regionId < 5) regionId + 1 else null
        val quests = _save.value.completedQuests.toMutableSet()
        quests += "main_region_$regionId"
        if (regionId == 2 && runWrong == 0) quests += "mentor_region2_flawless"
        val stars = when {
            runWrong == 0 -> 3
            runWrong <= 2 -> 2
            else -> 1
        }
        _lastRunStars.value = stars
        updateSave {
            it.copy(
                unlockedRegion = maxOf(it.unlockedRegion, nextRegion ?: it.unlockedRegion),
                completedQuests = quests,
                starsByRegion = it.starsByRegion +
                    (regionId.toString() to maxOf(stars, it.starsByRegion[regionId.toString()] ?: 0))
            )
        }
        addRunRecord(runDamage, regionId)
        _runResult.value = RunResult.Victory(regionId, runDamage, runGold, runXp, nextRegion)
        battleGen++
        battleState = null
        bossBattle = null
        _battle.value = null
    }

    private fun addRunRecord(damage: Long, regionId: Int) {
        val weekId = currentWeekId()
        updateSave { save ->
            val fame = (save.hallOfFame + RunRecord(damage, regionId, todayInMoscow().toString()))
                .sortedByDescending { it.damage }
                .take(10)
            val weekly = if (save.weeklyTournament.weekId == weekId) {
                save.weeklyTournament.copy(bestDamage = maxOf(save.weeklyTournament.bestDamage, damage))
            } else {
                WeeklyTournamentState(weekId, damage)
            }
            save.copy(hallOfFame = fame, weeklyTournament = weekly)
        }
    }

    /** Registers a feedback bundle for the UI: a new epoch re-arms effects,
     *  hit-stop is derived from the core tier and stays non-zero only while
     *  feedback is visible; [advanceAfterFeedback] clears it. */
    private fun registerFeedback(breakdown: DamageBreakdown?) {
        feedbackEpoch++
        pendingHitStopMs = if (breakdown != null) {
            hitStopMs(feedbackTier(breakdown.total, isCritical = false))
        } else {
            0L
        }
    }

    private fun emitBattle() {
        val region = battleRegion ?: run { _battle.value = null; return }
        val monster = queue.getOrNull(monsterIndex) ?: run { _battle.value = null; return }
        val hp = battleState?.monsterHp ?: bossBattle?.hp ?: 0
        val maxHp = battleState?.monsterMaxHp ?: bossBattle?.maxHp ?: monster.hp
        val lives = battleState?.lives ?: bossBattle?.lives ?: 0
        val maxLives = equippedArmor().maxLives
        val animation = battleState?.currentAnimation
            ?: bossBattle?.currentAnimation
            ?: CombatAnimationState.IDLE
        _battle.value = BattleSnapshot(
            regionId = region.id,
            monsterIndex = monsterIndex,
            monsterTotal = queue.size,
            monster = monster,
            isBoss = monster.isBoss,
            monsterHp = hp,
            monsterMaxHp = maxHp,
            lives = lives,
            maxLives = maxLives,
            phase = bossBattle?.phase ?: 1,
            phaseBannerPhase = phaseBannerPhase,
            problem = currentProblem,
            answerMode = currentChallenge?.answerMode ?: AnswerMode.NUMPAD,
            answerOptions = currentChallenge?.options ?: emptyList(),
            targetStepIndex = currentChallenge?.targetStepIndex ?: -1,
            feedback = feedback,
            fallen = fallen,
            hintUsed = hintUsed,
            hintDigit = hintDigit,
            animation = animation,
            runDamage = runDamage,
            strikeDifficulty = strikeDifficulty,
            strikeOperation = strikeOperation,
            feedbackEpoch = feedbackEpoch,
            hitStopMs = if (feedback != null) pendingHitStopMs else 0L,
            enemyIntent = enemyIntent,
            heat = heat.level,
            combo = combo,
            action = strikeAction
        )
    }

    fun startForge(swordId: String): Boolean {
        val sword = Equipment.swordById(swordId) ?: return false
        val level = _save.value.forgeLevels[swordId] ?: 0
        val attempt = Forge.startForge(swordId, level) ?: run {
            _notice.value = R.string.forge_max_level
            return false
        }
        val price = Forge.forgePrice(sword, level)
        _forge.value = ForgeUiState(swordId, attempt, forgeProblem(sword), price, null, ForgeResult.IN_PROGRESS)
        return true
    }

    private fun forgeProblem(sword: com.mathblade.core.SwordDef): MathProblem {
        val ops = sword.typeBonusPercent.keys.toList()
            .ifEmpty { if (sword.id == "archmage") ALL_OPERATIONS else listOf(Operation.ADD) }
        val difficulty = World.regionById(sword.regionObtained)?.difficulty
            ?: com.mathblade.core.Difficulty.EASY
        return ProblemGenerator.generateMixed(difficulty, ops, rng)
    }

    fun submitForgeAnswer(answerText: String?, quotientText: String?, remainderText: String?): Boolean {
        val state = _forge.value ?: return false
        val problem = state.problem ?: return false
        if (state.finished != ForgeResult.IN_PROGRESS) return false
        val correct: Boolean = if (problem.operation == Operation.REMAINDER) {
            val q = parseAnswer(quotientText) ?: return false
            val r = parseAnswer(remainderText) ?: return false
            checkRemainderAnswer(problem, q, r)
        } else {
            val a = parseAnswer(answerText) ?: return false
            checkAnswer(problem, a)
        }
        val sword = Equipment.swordById(state.swordId) ?: return false
        val attempt = Forge.recordForgeAnswer(state.attempt, correct)
        val result = Forge.resultOf(attempt)
        when (result) {
            ForgeResult.SUCCESS -> {
                val applied = Forge.applyForgeSuccess(_save.value.gold, sword, attempt.targetLevel, _save.value.forgeLevels)
                if (applied == null) {
                    _notice.value = R.string.notice_not_enough_gold
                    _forge.value = state.copy(attempt = attempt, lastCorrect = correct, finished = ForgeResult.FAILED)
                } else {
                    val quests = _save.value.completedQuests.toMutableSet()
                    if (attempt.targetLevel == 1) quests += "forge_level1"
                    updateSave {
                        it.copy(gold = applied.newGold, forgeLevels = applied.newForgeLevels, completedQuests = quests)
                    }
                    _forge.value = state.copy(attempt = attempt, lastCorrect = correct, finished = ForgeResult.SUCCESS)
                }
            }
            ForgeResult.FAILED -> {
                _forge.value = state.copy(attempt = attempt, lastCorrect = correct, finished = ForgeResult.FAILED)
            }
            ForgeResult.IN_PROGRESS -> {
                _forge.value = state.copy(
                    attempt = attempt,
                    problem = forgeProblem(sword),
                    lastCorrect = correct,
                    finished = ForgeResult.IN_PROGRESS
                )
            }
        }
        return true
    }

    fun cancelForge() { _forge.value = null }

    fun startDaily(): Boolean {
        val today = todayInMoscow()
        if (!_save.value.daily.canStartToday(today)) {
            _notice.value = R.string.daily_already_done
            return false
        }
        updateSave { it.copy(daily = it.daily.startToday(today)) }
        val save = _save.value
        // Training thresholds honor the balance config (code fallback).
        val base = TrainingFromConfig.difficulty(_appConfig.value?.balance, save.xp)
        val totalAttempts = save.attemptsByOp.values.sum()
        val totalCorrect = save.correctByOp.values.sum()
        val difficulty = AdaptiveDifficulty.effectiveDifficulty(base, totalAttempts, totalCorrect)
        dailyStats.clear()
        dailyProblems = generateAdaptiveList(
            difficulty = difficulty,
            operations = ALL_OPERATIONS,
            count = 10,
            rng = rng,
            attemptsByOp = save.attemptsByOp,
            correctByOp = save.correctByOp
        )
        dailyShownAtMs = SystemClock.elapsedRealtime()
        _daily.value = DailyUiState(0, dailyProblems.firstOrNull(), 0, 0, false, difficulty)
        return true
    }

    fun submitDailyAnswer(answerText: String?, quotientText: String?, remainderText: String?): Boolean {
        val state = _daily.value ?: return false
        if (state.finished) return false
        val problem = state.problem ?: return false
        val correct: Boolean = if (problem.operation == Operation.REMAINDER) {
            val q = parseAnswer(quotientText) ?: return false
            val r = parseAnswer(remainderText) ?: return false
            checkRemainderAnswer(problem, q, r)
        } else {
            val a = parseAnswer(answerText) ?: return false
            checkAnswer(problem, a)
        }
        val elapsed = SystemClock.elapsedRealtime() - dailyShownAtMs
        val gained = if (correct) dailyChallengeScore(state.difficulty, elapsed) else 0
        val score = state.score + gained
        val correctCount = state.correctCount + if (correct) 1 else 0
        val opId = problem.operation.id
        val current = dailyStats[opId] ?: Pair(0, 0)
        dailyStats[opId] = Pair(current.first + 1, current.second + if (correct) 1 else 0)
        if (state.index >= 9) {
            val today = todayInMoscow()
            val reward = dailyReward()
            updateSave {
                var next = it.copy(
                    gold = it.gold + reward.gold,
                    xp = it.xp + reward.xp,
                    completedQuests = it.completedQuests + "herald_daily"
                )
                for ((entryOp, pair) in dailyStats) {
                    next = next.copy(
                        attemptsByOp = next.attemptsByOp + (entryOp to ((next.attemptsByOp[entryOp] ?: 0) + pair.first)),
                        correctByOp = next.correctByOp + (entryOp to ((next.correctByOp[entryOp] ?: 0) + pair.second))
                    )
                }
                next
            }
            dailyStats.clear()
            saveDailyBest(today.toString(), score)
            _daily.value = state.copy(score = score, correctCount = correctCount, finished = true)
        } else {
            dailyShownAtMs = SystemClock.elapsedRealtime()
            _daily.value = state.copy(
                index = state.index + 1,
                problem = dailyProblems.getOrNull(state.index + 1),
                score = score,
                correctCount = correctCount
            )
        }
        return true
    }

    fun closeDaily() { _daily.value = null }

    private fun saveDailyBest(date: String, score: Int) {
        val today = todayInMoscow()
        val kept = _dailyBest.value.filter { (d, _) ->
            runCatching { LocalDate.parse(d) }.getOrNull()?.let { !it.isBefore(today.minusDays(6)) } ?: false
        }.toMutableList()
        val existing = kept.indexOfFirst { it.first == date }
        if (existing >= 0) {
            if (score > kept[existing].second) kept[existing] = date to score
        } else {
            kept += date to score
        }
        _dailyBest.value = kept.sortedByDescending { it.second }
        persistMeta()
    }

    fun bestDaily7Days(): Int = _dailyBest.value.maxOfOrNull { it.second } ?: 0

    fun buyArmor(armorId: String): Boolean {
        val def = Equipment.armorById(armorId) ?: return false
        if (def.requiredRegionCleared > 0 && _save.value.unlockedRegion <= def.requiredRegionCleared) return false
        if (_save.value.gold < def.price) {
            _notice.value = R.string.notice_not_enough_gold
            return false
        }
        _ownedArmors.value = _ownedArmors.value + armorId
        updateSave { it.copy(gold = it.gold - def.price, armorId = armorId) }
        persistMeta()
        _notice.value = R.string.notice_bought
        return true
    }

    fun equipArmor(armorId: String): Boolean {
        if (armorId !in _ownedArmors.value) return false
        updateSave { it.copy(armorId = armorId) }
        _notice.value = R.string.notice_equipped
        return true
    }

    fun buyAmulet(amuletId: String): Boolean {
        val def = Equipment.amuletById(amuletId) ?: return false
        if (def.requiredRegionCleared > 0 && _save.value.unlockedRegion <= def.requiredRegionCleared) return false
        if (_save.value.gold < def.price) {
            _notice.value = R.string.notice_not_enough_gold
            return false
        }
        _ownedAmulets.value = _ownedAmulets.value + amuletId
        updateSave { it.copy(gold = it.gold - def.price, amuletId = amuletId) }
        persistMeta()
        _notice.value = R.string.notice_bought
        return true
    }

    fun equipAmulet(amuletId: String): Boolean {
        if (amuletId !in _ownedAmulets.value) return false
        updateSave { it.copy(amuletId = if (_save.value.amuletId == amuletId) null else amuletId) }
        _notice.value = R.string.notice_equipped
        return true
    }

    fun equipSword(swordId: String): Boolean {
        if (!isSwordOwned(swordId)) return false
        updateSave { it.copy(equippedSword = swordId) }
        _notice.value = R.string.notice_equipped
        return true
    }

    fun claimRecordChest(): Boolean {
        if (_save.value.hallOfFame.isEmpty()) {
            _notice.value = R.string.chest_record_empty
            return false
        }
        if ("chest_record" in _save.value.completedQuests) {
            _notice.value = R.string.chest_record_claimed
            return false
        }
        updateSave {
            it.copy(
                gold = it.gold + recordChestGold(),
                completedQuests = it.completedQuests + "chest_record"
            )
        }
        _notice.value = R.string.notice_bought
        return true
    }

    fun addArenaResult(playerWon: Boolean, @Suppress("UNUSED_PARAMETER") draw: Boolean, ratingDelta: Int, gold: Int, xp: Int) {
        updateSave {
            it.copy(
                gold = it.gold + gold,
                xp = it.xp + xp,
                pvpWins = it.pvpWins + if (playerWon) 1 else 0,
                pvpRating = (it.pvpRating + ratingDelta).coerceAtLeast(0)
            )
        }
    }

    private fun vibrator(): Vibrator? =
        getApplication<Application>().getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    fun vibrateCorrect() {
        audio.playCorrect(settings.value.sfxEnabled)
        if (!_haptics.value || !settings.value.hapticsEnabled) return
        vibrator()?.takeIf { it.hasVibrator() }
            ?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun vibrateWrong() {
        audio.playWrong(settings.value.sfxEnabled)
        if (!_haptics.value || !settings.value.hapticsEnabled) return
        vibrator()?.takeIf { it.hasVibrator() }
            ?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun parseDailyBest(raw: String?): List<Pair<String, Int>> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { part ->
            val kv = part.split(":")
            if (kv.size == 2) {
                val score = kv[1].toIntOrNull() ?: return@mapNotNull null
                kv[0] to score
            } else null
        }
    }

    private fun formatDailyBest(list: List<Pair<String, Int>>): String =
        list.joinToString(";") { (date, score) -> "$date:$score" }

    private fun parseCsv(raw: String?): Set<String> =
        raw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
}
