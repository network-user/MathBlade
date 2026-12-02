package com.mathblade.core

import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Local, offline implementations of the service interfaces. No Android
 * dependencies; the ViewModel wires them to DataStore on a later stage.
 */

/** In-memory leaderboard, thread-safe, best-first on read. */
class LocalLeaderboardService : ILeaderboardService {
    private val entries = ConcurrentLinkedQueue<LeaderboardEntry>()

    override fun submit(entry: LeaderboardEntry) {
        if (entry.value < 0) return
        entries.add(entry)
    }

    override fun top(type: LeaderboardType, limit: Int): List<LeaderboardEntry> {
        if (limit <= 0) return emptyList()
        return entries
            .filter { it.type == type }
            .sortedByDescending { it.value }
            .take(limit)
    }

    override fun best(type: LeaderboardType): LeaderboardEntry? =
        top(type, 1).firstOrNull()

    fun clear() {
        entries.clear()
    }
}

/**
 * In-memory profile. [syncFrom] refreshes it from a SaveData snapshot,
 * deriving the title from total damage with the :core thresholds.
 */
class LocalProfileService : IProfileService {
    @Volatile
    private var current: ProfileSnapshot = ProfileSnapshot(0, 0, Titles.APPRENTICE, 0L, 0, 0)

    override fun snapshot(): ProfileSnapshot = current

    fun syncFrom(save: SaveData) {
        current = ProfileSnapshot(
            gold = save.gold,
            xp = save.xp,
            titleId = Titles.titleFor(save.totalDamage),
            totalDamage = save.totalDamage,
            totalSolved = save.totalSolved,
            totalCorrect = save.totalCorrect
        )
    }
}

/** Loopback transport: send() echoes the payload to the local listener. */
class LocalLoopbackTransport : INetworkTransport {
    @Volatile
    private var listener: TransportListener? = null

    @Volatile
    private var running: Boolean = false

    override fun start(target: TransportListener): Boolean {
        if (running) return false
        listener = target
        running = true
        return true
    }

    override fun stop() {
        val wasRunning = running
        running = false
        listener = null
        if (wasRunning) {
            // A closed event does not go through listener: it is gone.
        }
    }

    override fun send(payload: String): Boolean {
        if (!running) return false
        listener?.onMessage(payload)
        return true
    }

    override fun isRunning(): Boolean = running
}

/**
 * Local match: one handle, loopback delivery. Commands sent by one side
 * are delivered to the same handle's listener (a single-actor scaffold
 * until the arena stage builds two sides).
 */
class LoopbackMatchHandle(matchId: String) : MatchHandle {
    override val matchId: String = matchId
    @Volatile
    private var commandListener: ((MatchCommand) -> Unit)? = null
    @Volatile
    private var closed: Boolean = false

    override fun send(command: MatchCommand) {
        if (closed) return
        commandListener?.invoke(command)
    }

    override fun onCommand(listener: (MatchCommand) -> Unit) {
        commandListener = listener
    }

    override fun close() {
        closed = true
        commandListener = null
    }
}

class LocalMatchService : IMatchService {
    override fun createLocalMatch(config: MatchConfig): MatchHandle? =
        if (config.bestOf >= 1) LoopbackMatchHandle(UUID.randomUUID().toString()) else null

    override fun remoteSupportAvailable(): Boolean = false
}
