package com.mathblade.app

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mathblade.core.ArenaRating
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Separate PvP storage: rating, counters, match history, chosen deck. */
private val Context.arenaDataStore by preferencesDataStore(name = "arena_prefs")

data class ArenaRecord(
    val playerRating: Int,
    val wins: Int,
    val losses: Int,
    /** "date;W|L|D;delta;bot" entries, newest first, last 20. */
    val history: List<String> = emptyList(),
    val deck: List<String> = emptyList()
)

class ArenaPrefs(private val context: Context) {

    val records: Flow<ArenaRecord> = context.arenaDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            ArenaRecord(
                playerRating = prefs[KEY_RATING] ?: ArenaRating.START_RATING,
                wins = prefs[KEY_WINS] ?: 0,
                losses = prefs[KEY_LOSSES] ?: 0,
                history = (prefs[KEY_HISTORY] ?: "").split("|").filter { it.isNotBlank() },
                deck = (prefs[KEY_DECK] ?: "").split(",").filter { it.isNotEmpty() }
            )
        }

    suspend fun currentRating(): Int =
        context.arenaDataStore.data.first()[KEY_RATING] ?: ArenaRating.START_RATING

    suspend fun currentDeck(): List<String> =
        (context.arenaDataStore.data.first()[KEY_DECK] ?: "")
            .split(",").filter { it.isNotEmpty() }

    suspend fun saveDeck(deck: List<String>) {
        context.arenaDataStore.edit { prefs ->
            prefs[KEY_DECK] = deck.joinToString(",")
        }
    }

    suspend fun reset() {
        context.arenaDataStore.edit { it.clear() }
    }

    suspend fun applyResult(
        botId: String,
        playerWon: Boolean?,
        ratingDelta: Int,
        dateIso: String
    ) {
        context.arenaDataStore.edit { prefs ->
            val oldRating = prefs[KEY_RATING] ?: ArenaRating.START_RATING
            prefs[KEY_RATING] = (oldRating + ratingDelta).coerceAtLeast(0)
            val scoreChar = when (playerWon) { true -> "W"; false -> "L"; null -> "D" }
            if (playerWon == true) prefs[KEY_WINS] = (prefs[KEY_WINS] ?: 0) + 1
            if (playerWon == false) prefs[KEY_LOSSES] = (prefs[KEY_LOSSES] ?: 0) + 1
            val entry = dateIso + ";" + scoreChar + ";" + ratingDelta + ";" + botId.removePrefix("bot_")
            val old = (prefs[KEY_HISTORY] ?: "").split("|").filter { it.isNotBlank() }
            prefs[KEY_HISTORY] = (listOf(entry) + old).take(20).joinToString("|")
        }
    }

    private companion object {
        val KEY_RATING = intPreferencesKey("pvp_rating")
        val KEY_WINS = intPreferencesKey("pvp_wins")
        val KEY_LOSSES = intPreferencesKey("pvp_losses")
        val KEY_HISTORY = stringPreferencesKey("match_history")
        val KEY_DECK = stringPreferencesKey("arena_deck")
    }
}
