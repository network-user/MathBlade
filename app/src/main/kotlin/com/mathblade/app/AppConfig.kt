package com.mathblade.app

import android.content.Context
import com.mathblade.core.BalanceConfig
import com.mathblade.core.GameConfig
import com.mathblade.core.QuestTypesConfig
import com.mathblade.core.RewardsConfig
import com.mathblade.core.WorldConfig

/**
 * Loads JSON configs from assets/config at start. Never throws: any
 * broken or missing file yields null for its part and the game keeps
 * the :core tables. Until the arena stage switches content sources,
 * configs act as validated mirrors of the code defaults.
 */
object AppConfig {

    data class Loaded(
        val world: WorldConfig?,
        val rewards: RewardsConfig?,
        val balance: BalanceConfig?,
        val questTypes: QuestTypesConfig?
    )

    fun load(context: Context): Loaded {
        return Loaded(
            world = read(context, "config/monsters.json")?.let { GameConfig.parseWorld(it) },
            rewards = read(context, "config/rewards.json")?.let { GameConfig.parseRewards(it) },
            balance = read(context, "config/balance.json")?.let { GameConfig.parseBalance(it) },
            questTypes = read(context, "config/quest_types.json")?.let { GameConfig.parseQuestTypes(it) }
        )
    }

    private fun read(context: Context, path: String): String? = try {
        context.assets.open(path).bufferedReader().use { reader -> reader.readText() }
    } catch (_: Exception) {
        null
    }
}
