package com.mathblade.core

/**
 * Service interfaces for features that later move online. All ids are
 * language neutral. Local implementations live in LocalServices.kt.
 */

// ---- leaderboard ----

enum class LeaderboardType { PVE_RUN, PVP_WIN, ARENA_RECORD, DAILY_SCORE, STREAK }

data class LeaderboardEntry(
    val type: LeaderboardType,
    val value: Long,
    /** 0 when the entry is not tied to a region. */
    val regionId: Int = 0,
    /** ISO date string, YYYY-MM-DD; empty when absent. */
    val dateIso: String = ""
)

interface ILeaderboardService {
    fun submit(entry: LeaderboardEntry)
    /** Best-first list; limit <= 0 returns an empty list. */
    fun top(type: LeaderboardType, limit: Int): List<LeaderboardEntry>
    fun best(type: LeaderboardType): LeaderboardEntry?
}

// ---- profile ----

data class ProfileSnapshot(
    val gold: Int,
    val xp: Int,
    val titleId: String,
    val totalDamage: Long,
    val totalSolved: Int,
    val totalCorrect: Int
) {
    /** Accuracy in whole percents, 0..100. */
    val accuracyPercent: Int
        get() = if (totalSolved <= 0) 0 else (totalCorrect * 100 / totalSolved).coerceIn(0, 100)
}

interface IProfileService {
    fun snapshot(): ProfileSnapshot
}

// ---- match / transport (PvP groundwork; real matches arrive later) ----

data class MatchConfig(
    val seed: Long,
    val bestOf: Int = 1
)

data class MatchCommand(
    /** "player" / "opponent" for now; online stage expands this. */
    val actorId: String,
    /** Short command type id, e.g. "play_card", "answer". */
    val type: String,
    /** Optional payload; numbers and ids only. */
    val payload: String = ""
)

interface MatchHandle {
    val matchId: String
    fun send(command: MatchCommand)
    fun onCommand(listener: (MatchCommand) -> Unit)
    fun close()
}

interface IMatchService {
    /** A local (loopback) match; null when local matches are unavailable. */
    fun createLocalMatch(config: MatchConfig): MatchHandle?
    /** Remote matches arrive with the online stage; false there until then. */
    fun remoteSupportAvailable(): Boolean
}

interface TransportListener {
    fun onMessage(payload: String)
    fun onClosed()
}

interface INetworkTransport {
    /** Returns false when already started or the transport is unavailable. */
    fun start(listener: TransportListener): Boolean
    fun stop()
    fun send(payload: String): Boolean
    fun isRunning(): Boolean
}
