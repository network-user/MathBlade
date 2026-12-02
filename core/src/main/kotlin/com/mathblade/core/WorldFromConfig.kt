package com.mathblade.core

/**
 * Builds runtime regions from a parsed world config (app assets). The
 * conversion yields the same :core types (RegionDef / MonsterDef) that
 * BattleState and BossBattle already accept, so PvE actually consumes
 * the JSON content while the hard-coded tables stay as fallback.
 *
 * Boss phase plans come from the config too: [bossPhasesFromConfig]
 * returns the config plan when it exists, with the "all schools" mixed
 * pools attached for the archchancellor (the rule fixed in the spec).
 */
fun worldFromConfig(config: WorldConfig): List<RegionDef> =
    config.regions.map { region ->
        RegionDef(
            id = region.id,
            nameId = region.nameId,
            monsters = region.monsters.filter { !it.isBoss }.map { it.toDef() },
            boss = region.boss.toDef(),
            difficulty = region.difficulty
        )
    }

private fun MonsterConfig.toDef(): MonsterDef =
    MonsterDef(
        id = id,
        regionId = regionId,
        operation = operation,
        hp = hp,
        goldReward = goldReward,
        xpReward = xpReward,
        isBoss = isBoss,
        phases = phases
    )

/**
 * The boss phase plan of a config, or null when the config has no plan
 * for this boss. The archchancellor draws mixed problems from all
 * schools in every phase, matching the hard-coded table.
 */
fun bossPhasesFromConfig(bossId: String, config: WorldConfig): List<BossPhase>? {
    val plan = config.regions
        .firstOrNull { it.boss.id == bossId }
        ?.bossPhasePlan
        .orEmpty()
    if (plan.isEmpty()) return null
    val all = Operation.entries.toList()
    val mixed = bossId == "archchancellor" && plan.size >= 3
    return plan.map { BossPhase(it.operation, it.difficulty, if (mixed) all else null) }
}
