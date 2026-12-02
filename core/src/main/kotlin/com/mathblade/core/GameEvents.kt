package com.mathblade.core

/**
 * Combat events. Payloads are numbers and ids only: :app turns them
 * into player text. The bus decouples screens from direct reads of
 * BattleState/BossBattle; full UI switch happens on the "juice" stage.
 */
sealed interface GameEvent {
    /** A correct answer dealt damage to the current monster. */
    data class DamageDealt(val total: Int, val monsterHpLeft: Int) : GameEvent

    /** A wrong answer cost the hero one life. */
    data class HeroHurt(val livesLeft: Int) : GameEvent

    /** A monster reached 0 HP; regular monsters carry their id in :app. */
    data class MonsterDefeated(val monsterId: String, val isBoss: Boolean) : GameEvent

    /** A boss phase fired; [grantedLife] is true when a life was returned. */
    data class BossPhaseChanged(val toPhase: Int, val grantedLife: Boolean) : GameEvent

    /** The hero lost every life; the run is over. */
    data class RunEnded(val runDamage: Long) : GameEvent

    /** The boss of the region fell; the region is cleared. */
    data class RegionCleared(val regionId: Int, val runDamage: Long) : GameEvent
}

/** Removes one subscription returned by [GameEventBus.subscribe]. */
fun interface GameEventSubscription {
    fun unsubscribe()
}

/**
 * Minimal thread-safe pub/sub. Combat classes post events; the ViewModel
 * bridges them to Compose state. Listeners run on the posting thread.
 */
class GameEventBus {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(GameEvent) -> Unit>()

    fun subscribe(listener: (GameEvent) -> Unit): GameEventSubscription {
        listeners.add(listener)
        return GameEventSubscription { listeners.remove(listener) }
    }

    fun post(event: GameEvent) {
        for (listener in listeners) listener(event)
    }

    fun clear() {
        listeners.clear()
    }
}
