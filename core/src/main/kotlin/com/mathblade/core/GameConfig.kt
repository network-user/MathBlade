package com.mathblade.core

/**
 * Config layer. Content (monsters, waves, rewards, balance, quest types)
 * is data, not code: :app reads JSON from assets and hands the string to
 * the parse functions here. The defaults mirror the hard-coded tables in
 * World/Equipment/Economy/Difficulty/Forge/Training/Titles; CoreRuntimeTest
 * asserts config == code. Parsing never throws: a broken or incomplete
 * config returns null and the caller keeps the :core defaults.
 */

data class MonsterConfig(
    val id: String,
    val regionId: Int,
    val operation: Operation,
    val hp: Int,
    val goldReward: Int,
    val xpReward: Int,
    val isBoss: Boolean,
    val phases: Int
)

data class BossPhaseConfig(val operation: Operation, val difficulty: Difficulty)

data class RegionConfig(
    val id: Int,
    val nameId: String,
    val difficulty: Difficulty,
    val monsters: List<MonsterConfig>,
    val boss: MonsterConfig,
    val bossPhasePlan: List<BossPhaseConfig>
)

data class WorldConfig(val regions: List<RegionConfig>)

data class RewardsConfig(
    val dailyGold: Int,
    val dailyXp: Int,
    val recordChestGold: Int,
    val recordChestXp: Int,
    val errandGold: Int,
    val errandXp: Int,
    val contractGold: Int,
    val contractXp: Int
)

data class DifficultyConfig(val id: Difficulty, val baseDamage: Int, val normSeconds: Int)

data class SwordConfig(
    val id: String,
    val multiplier: Double,
    val speedCapBonus: Double,
    val typeBonuses: Map<Operation, Double>,
    val preciseBonus: Int,
    val regionObtained: Int
)

data class ArmorConfig(val id: String, val maxLives: Int, val price: Int, val requiredRegionCleared: Int)

data class AmuletConfig(val id: String, val price: Int, val requiredRegionCleared: Int)

data class BalanceConfig(
    val difficulties: List<DifficultyConfig>,
    val speedMin: Double,
    val speedMax: Double,
    val preciseSpeedThreshold: Double,
    val forgeNeedCorrect: Int,
    val forgeMaxWrong: Int,
    val forgeMaxLevel: Int,
    val forgePriceBase: Int,
    val forgeStepBonus: Double,
    val trainingMediumXp: Int,
    val trainingHardXp: Int,
    val swords: List<SwordConfig>,
    val armors: List<ArmorConfig>,
    val amulets: List<AmuletConfig>
)

data class TitleConfig(val id: String, val minDamage: Long)

data class QuestTypesConfig(
    val mainQuests: List<String>,
    val sideQuests: List<String>,
    val contracts: List<String>,
    val errands: List<String>,
    val titles: List<TitleConfig>
)

object GameConfig {

    // ---- parsing helpers ----

    private fun mapOf(value: Any?): Map<*, *>? = value as? Map<*, *>
    private fun listOf(value: Any?): List<Any?> = (value as? List<*>) ?: emptyList()
    private fun text(map: Map<*, *>, key: String): String? = map[key] as? String
    private fun intOf(map: Map<*, *>, key: String): Int? = (map[key] as? Number)?.toInt()
    private fun longOf(map: Map<*, *>, key: String): Long? = (map[key] as? Number)?.toLong()
    private fun doubleOf(map: Map<*, *>, key: String): Double? = (map[key] as? Number)?.toDouble()
    private fun booleanOf(map: Map<*, *>, key: String, fallback: Boolean): Boolean =
        map[key] as? Boolean ?: fallback

    private fun operationOf(id: String?): Operation? = Operation.fromId(id ?: "")

    private fun difficultyOf(id: String?): Difficulty? =
        Difficulty.entries.firstOrNull { it.name == id }

    // ---- monsters / regions ----

    private fun parseMonster(raw: Any?): MonsterConfig? {
        val map = mapOf(raw) ?: return null
        val id = text(map, "id") ?: return null
        if (id.isBlank()) return null
        val regionId = intOf(map, "regionId") ?: return null
        val operation = operationOf(text(map, "operation")) ?: return null
        val hp = intOf(map, "hp") ?: return null
        val gold = intOf(map, "gold") ?: return null
        val xp = intOf(map, "xp") ?: return null
        val isBoss = booleanOf(map, "boss", false)
        val phases = intOf(map, "phases") ?: 1
        if (hp <= 0 || gold < 0 || xp < 0 || phases < 1) return null
        if (!isBoss && phases != 1) return null
        return MonsterConfig(id, regionId, operation, hp, gold, xp, isBoss, phases)
    }

    private fun parsePhasePlan(raw: Any?): List<BossPhaseConfig>? {
        if (raw == null) return emptyList()
        val phases = mutableListOf<BossPhaseConfig>()
        for (item in listOf(raw)) {
            val map = mapOf(item) ?: return null
            val operation = operationOf(text(map, "operation")) ?: return null
            val difficulty = difficultyOf(text(map, "difficulty")) ?: return null
            phases.add(BossPhaseConfig(operation, difficulty))
        }
        return phases
    }

    private fun parseRegion(raw: Any?): RegionConfig? {
        val map = mapOf(raw) ?: return null
        val id = intOf(map, "id") ?: return null
        val nameId = text(map, "nameId") ?: return null
        if (nameId.isBlank()) return null
        val difficulty = difficultyOf(text(map, "difficulty")) ?: return null
        val monsterList = mutableListOf<MonsterConfig>()
        for (item in listOf(map["monsters"])) {
            monsterList.add(parseMonster(item) ?: return null)
        }
        val boss = parseMonster(map["boss"]) ?: return null
        if (!boss.isBoss) return null
        if (boss.regionId != id) return null
        for (monster in monsterList) {
            if (monster.regionId != id) return null
        }
        val phasePlan = parsePhasePlan(map["bossPhasePlan"]) ?: return null
        return RegionConfig(id, nameId, difficulty, monsterList, boss, phasePlan)
    }

    /** Returns null on any structural or value problem; never throws. */
    fun parseWorld(json: String): WorldConfig? {
        return try {
            val parsed = JsonParser(json).parseDocument()
            val root = mapOf(parsed) ?: return null
            val regions = mutableListOf<RegionConfig>()
            for (item in listOf(root["regions"])) {
                regions.add(parseRegion(item) ?: return null)
            }
            if (regions.isEmpty()) return null
            WorldConfig(regions)
        } catch (_: Exception) {
            null
        }
    }

    // ---- rewards ----

    private fun parseReward(map: Map<*, *>): Pair<Int, Int>? {
        val gold = intOf(map, "gold") ?: return null
        val xp = intOf(map, "xp") ?: return null
        if (gold < 0 || xp < 0) return null
        return gold to xp
    }

    fun parseRewards(json: String): RewardsConfig? {
        return try {
            val root = mapOf(JsonParser(json).parseDocument()) ?: return null
            val daily = parseReward(mapOf(root["daily"]) ?: return null) ?: return null
            val chest = parseReward(mapOf(root["recordChest"]) ?: return null) ?: return null
            val errand = parseReward(mapOf(root["errand"]) ?: return null) ?: return null
            val contract = parseReward(mapOf(root["contract"]) ?: return null) ?: return null
            RewardsConfig(
                daily.first, daily.second,
                chest.first, chest.second,
                errand.first, errand.second,
                contract.first, contract.second
            )
        } catch (_: Exception) {
            null
        }
    }

    // ---- balance ----

    private fun parseTypeBonusMap(raw: Any?): Map<Operation, Double>? {
        if (raw == null) return emptyMap()
        val map = mapOf(raw) ?: return null
        val result = linkedMapOf<Operation, Double>()
        for ((k, v) in map) {
            if (k !is String) return null
            val v = v as? Number ?: return null
            val operation = operationOf(k) ?: return null
            result[operation] = v.toDouble()
        }
        return result
    }

    private fun parseSword(raw: Any?): SwordConfig? {
        val map = mapOf(raw) ?: return null
        val id = text(map, "id") ?: return null
        if (id.isBlank()) return null
        val multiplier = doubleOf(map, "multiplier") ?: return null
        val capBonus = doubleOf(map, "speedCapBonus") ?: return null
        val bonuses = parseTypeBonusMap(map["typeBonuses"]) ?: return null
        val precise = intOf(map, "preciseBonus") ?: return null
        val region = intOf(map, "regionObtained") ?: return null
        if (multiplier <= 0.0 || precise < 0 || region < 1) return null
        return SwordConfig(id, multiplier, capBonus, bonuses, precise, region)
    }

    private fun parseArmor(raw: Any?): ArmorConfig? {
        val map = mapOf(raw) ?: return null
        val id = text(map, "id") ?: return null
        val maxLives = intOf(map, "maxLives") ?: return null
        val price = intOf(map, "price") ?: return null
        val required = intOf(map, "requiredRegionCleared") ?: return null
        if (id.isBlank() || maxLives < 1 || price < 0 || required < 0) return null
        return ArmorConfig(id, maxLives, price, required)
    }

    private fun parseAmulet(raw: Any?): AmuletConfig? {
        val map = mapOf(raw) ?: return null
        val id = text(map, "id") ?: return null
        val price = intOf(map, "price") ?: return null
        val required = intOf(map, "requiredRegionCleared") ?: return null
        if (id.isBlank() || price < 0 || required < 0) return null
        return AmuletConfig(id, price, required)
    }

    fun parseBalance(json: String): BalanceConfig? {
        return try {
            val root = mapOf(JsonParser(json).parseDocument()) ?: return null
            val difficulties = mutableListOf<DifficultyConfig>()
            for (item in listOf(root["difficulties"])) {
                val map = mapOf(item) ?: return null
                val id = difficultyOf(text(map, "id")) ?: return null
                val baseDamage = intOf(map, "baseDamage") ?: return null
                val normSeconds = intOf(map, "normSeconds") ?: return null
                if (baseDamage <= 0 || normSeconds <= 0) return null
                difficulties.add(DifficultyConfig(id, baseDamage, normSeconds))
            }
            if (difficulties.size != Difficulty.entries.size) return null

            val speed = mapOf(root["speed"]) ?: return null
            val speedMin = doubleOf(speed, "min") ?: return null
            val speedMax = doubleOf(speed, "max") ?: return null
            if (speedMin <= 0.0 || speedMax < speedMin) return null

            val precise = mapOf(root["precise"]) ?: return null
            val threshold = doubleOf(precise, "threshold") ?: return null

            val forge = mapOf(root["forge"]) ?: return null
            val needCorrect = intOf(forge, "needCorrect") ?: return null
            val maxWrong = intOf(forge, "maxWrong") ?: return null
            val maxLevel = intOf(forge, "maxLevel") ?: return null
            val priceBase = intOf(forge, "priceBase") ?: return null
            val stepBonus = doubleOf(forge, "stepBonus") ?: return null
            if (needCorrect < 1 || maxWrong < 1 || maxLevel < 1 || priceBase < 0) return null

            val training = mapOf(root["training"]) ?: return null
            val mediumXp = intOf(training, "mediumXp") ?: return null
            val hardXp = intOf(training, "hardXp") ?: return null
            if (mediumXp < 0 || hardXp <= mediumXp) return null

            val equipment = mapOf(root["equipment"]) ?: return null
            val swords = mutableListOf<SwordConfig>()
            for (item in listOf(equipment["swords"])) swords.add(parseSword(item) ?: return null)
            if (swords.isEmpty()) return null
            val armors = mutableListOf<ArmorConfig>()
            for (item in listOf(equipment["armors"])) armors.add(parseArmor(item) ?: return null)
            if (armors.isEmpty()) return null
            val amulets = mutableListOf<AmuletConfig>()
            for (item in listOf(equipment["amulets"])) amulets.add(parseAmulet(item) ?: return null)

            BalanceConfig(
                difficulties, speedMin, speedMax, threshold,
                needCorrect, maxWrong, maxLevel, priceBase, stepBonus,
                mediumXp, hardXp, swords, armors, amulets
            )
        } catch (_: Exception) {
            null
        }
    }

    // ---- quest types ----

    private fun parseIdList(root: Map<*, *>, key: String): List<String>? {
        val list = mutableListOf<String>()
        for (item in listOf(root[key])) {
            val id = item as? String ?: return null
            if (id.isBlank()) return null
            list.add(id)
        }
        return list
    }

    fun parseQuestTypes(json: String): QuestTypesConfig? {
        return try {
            val root = mapOf(JsonParser(json).parseDocument()) ?: return null
            val main = parseIdList(root, "mainQuests") ?: return null
            val side = parseIdList(root, "sideQuests") ?: return null
            val contracts = parseIdList(root, "contracts") ?: return null
            val errands = parseIdList(root, "errands") ?: return null
            if (main.isEmpty() || errands.isEmpty()) return null
            val titles = mutableListOf<TitleConfig>()
            for (item in listOf(root["titles"])) {
                val map = mapOf(item) ?: return null
                val id = text(map, "id") ?: return null
                val minDamage = longOf(map, "minDamage") ?: return null
                if (id.isBlank() || minDamage < 0) return null
                titles.add(TitleConfig(id, minDamage))
            }
            if (titles.isEmpty()) return null
            QuestTypesConfig(main, side, contracts, errands, titles)
        } catch (_: Exception) {
            null
        }
    }

    // ---- default config text (mirrors the :core code tables) ----

    /** Hand-built JSON, the exact companion of app/src/main/assets/config/monsters.json. */
    fun defaultWorldConfigJson(): String {
        val sb = StringBuilder()
        sb.append("{\"regions\":[")
        World.regions.forEachIndexed { index, region ->
            if (index > 0) sb.append(",")
            sb.append("{\"id\":").append(region.id)
            sb.append(",\"nameId\":\"").append(region.nameId).append("\"")
            sb.append(",\"difficulty\":\"").append(region.difficulty.name).append("\"")
            sb.append(",\"monsters\":[")
            region.monsters.forEachIndexed { mi, m ->
                if (mi > 0) sb.append(",")
                sb.append(monsterJson(m))
            }
            sb.append("],\"boss\":").append(monsterJson(region.boss))
            val plan = World.bossPhases(region.boss.id)
            sb.append(",\"bossPhasePlan\":[")
            plan.forEachIndexed { pi, p ->
                if (pi > 0) sb.append(",")
                sb.append("{\"operation\":\"").append(p.operation.id)
                sb.append("\",\"difficulty\":\"").append(p.difficulty.name).append("\"}")
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun monsterJson(m: MonsterDef): String =
        "{\"id\":\"" + m.id + "\"" +
            ",\"regionId\":" + m.regionId +
            ",\"operation\":\"" + m.operation.id + "\"" +
            ",\"hp\":" + m.hp +
            ",\"gold\":" + m.goldReward +
            ",\"xp\":" + m.xpReward +
            ",\"boss\":" + m.isBoss +
            ",\"phases\":" + m.phases + "}"

    fun defaultRewardsConfigJson(): String =
        "{\"daily\":{\"gold\":" + Economy.dailyReward.gold + ",\"xp\":" + Economy.dailyReward.xp + "}" +
            ",\"recordChest\":{\"gold\":" + Economy.recordChestReward.gold + ",\"xp\":" + Economy.recordChestReward.xp + "}" +
            ",\"errand\":{\"gold\":" + Economy.errandReward.gold + ",\"xp\":" + Economy.errandReward.xp + "}" +
            ",\"contract\":{\"gold\":" + Economy.contractReward.gold + ",\"xp\":" + Economy.contractReward.xp + "}}"

    fun defaultBalanceConfigJson(): String {
        val sb = StringBuilder()
        sb.append("{\"difficulties\":[")
        Difficulty.entries.forEachIndexed { i, d ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":\"").append(d.name).append("\",\"baseDamage\":").append(d.baseDamage)
                .append(",\"normSeconds\":").append(d.normSeconds).append("}")
        }
        sb.append("],\"speed\":{\"min\":0.6,\"max\":1.6}")
        sb.append(",\"precise\":{\"threshold\":1.3}")
        sb.append(",\"forge\":{\"needCorrect\":").append(Forge.NEED_CORRECT)
            .append(",\"maxWrong\":").append(Forge.MAX_WRONG)
            .append(",\"maxLevel\":").append(Forge.MAX_LEVEL)
            .append(",\"priceBase\":50,\"stepBonus\":0.05}")
        sb.append(",\"training\":{\"mediumXp\":500,\"hardXp\":1500}")
        sb.append(",\"equipment\":{\"swords\":[")
        Equipment.swords.forEachIndexed { i, s ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":\"").append(s.id).append("\",\"multiplier\":").append(format2(s.multiplier))
            sb.append(",\"speedCapBonus\":").append(format2(s.speedCapBonus))
            sb.append(",\"typeBonuses\":{")
            s.typeBonusPercent.entries.forEachIndexed { ti, (op, v) ->
                if (ti > 0) sb.append(",")
                sb.append("\"").append(op.id).append("\":").append(format2(v))
            }
            sb.append("},\"preciseBonus\":").append(s.preciseBonus)
                .append(",\"regionObtained\":").append(s.regionObtained).append("}")
        }
        sb.append("],\"armors\":[")
        Equipment.armors.forEachIndexed { i, a ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":\"").append(a.id).append("\",\"maxLives\":").append(a.maxLives)
                .append(",\"price\":").append(a.price)
                .append(",\"requiredRegionCleared\":").append(a.requiredRegionCleared).append("}")
        }
        sb.append("],\"amulets\":[")
        Equipment.amulets.forEachIndexed { i, a ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":\"").append(a.id).append("\",\"price\":").append(a.price)
                .append(",\"requiredRegionCleared\":").append(a.requiredRegionCleared).append("}")
        }
        sb.append("]}}")
        return sb.toString()
    }

    fun defaultQuestTypesJson(): String {
        val sb = StringBuilder()
        sb.append("{\"mainQuests\":[")
        Quests.mainQuests.forEachIndexed { i, q -> if (i > 0) sb.append(","); sb.append("\"").append(q.id).append("\"") }
        sb.append("],\"sideQuests\":[")
        Quests.sideQuests.forEachIndexed { i, q -> if (i > 0) sb.append(","); sb.append("\"").append(q.id).append("\"") }
        sb.append("],\"contracts\":[")
        Contracts.all.forEachIndexed { i, c -> if (i > 0) sb.append(","); sb.append("\"").append(c.id).append("\"") }
        sb.append("],\"errands\":[")
        DAILY_ERRAND_IDS.forEachIndexed { i, e -> if (i > 0) sb.append(","); sb.append("\"").append(e).append("\"") }
        sb.append("],\"titles\":[")
        val titles = listOf(
            Titles.APPRENTICE to 0L,
            Titles.SQUIRE to 1000L,
            Titles.KNIGHT to 5000L,
            Titles.MASTER to 15000L,
            Titles.ARCHMAGE to 30000L
        )
        titles.forEachIndexed { i, t ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":\"").append(t.first).append("\",\"minDamage\":").append(t.second).append("}")
        }
        sb.append("]}")
        return sb.toString()
    }
}
