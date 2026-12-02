package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1 -> v2 migration: backward compatibility and broken-input safety. */
class CoreMigrationTest {

    @Test
    fun `v1 save migrates to v2 with defaults for new fields`() {
        val v1 = "{\"version\":1,\"gold\":77,\"xp\":5,\"totalDamage\":1000," +
            "\"unlockedRegion\":2,\"equippedSword\":\"rusty\"}"
        val result = deserialize(v1)
        assertFalse(result.wasReset)
        assertTrue(result.migrated)
        assertEquals(2, result.save.version)
        assertEquals(77, result.save.gold)
        assertEquals(5, result.save.xp)
        assertEquals(1000L, result.save.totalDamage)
        assertEquals(2, result.save.unlockedRegion)
        assertEquals(0, result.save.pvpWins)
        assertEquals(1000, result.save.pvpRating)
        assertTrue(result.save.attemptsByOp.isEmpty())
        assertTrue(result.save.correctByOp.isEmpty())
        assertTrue(result.save.starsByRegion.isEmpty())
        assertTrue("rusty" in result.save.ownedSwords)
    }

    @Test
    fun `v2 save round-trips including new fields`() {
        val save = SaveData(
            gold = 2000,
            xp = 1800,
            pvpWins = 12,
            pvpRating = 1450,
            attemptsByOp = mapOf("add" to 30, "mul" to 18, "remainder" to 7),
            correctByOp = mapOf("add" to 27, "mul" to 15, "remainder" to 5),
            starsByRegion = mapOf("1" to 3, "2" to 2)
        )
        val result = deserialize(serialize(save))
        assertFalse(result.wasReset)
        assertFalse(result.migrated)
        assertEquals(save, result.save)
    }

    @Test
    fun `migrated v1 persists as v2 and reloads without migration`() {
        val v1 = "{\"version\":1,\"gold\":10,\"xp\":0,\"totalDamage\":0," +
            "\"unlockedRegion\":1}"
        val first = deserialize(v1)
        assertTrue(first.migrated)
        val second = deserialize(serialize(first.save))
        assertFalse(second.wasReset)
        assertFalse(second.migrated)
        assertEquals(first.save, second.save)
    }

    @Test
    fun `future version still resets without throwing`() {
        val v2 = serialize(SaveData(gold = 50))
        val broken = v2.replace("\"version\":2", "\"version\":99")
        val result = deserialize(broken)
        assertTrue(result.wasReset)
        assertEquals(SaveData(), result.save)
    }

    @Test
    fun `trailing garbage resets save without throwing`() {
        val json = serialize(SaveData(gold = 50)) + " trailing"
        val result = deserialize(json)
        assertTrue(result.wasReset)
        assertEquals(SaveData(), result.save)
    }

    @Test
    fun `new fields survive a broken-input reset`() {
        val reset = deserialize("")
        assertTrue(reset.wasReset)
        assertTrue(reset.save.pvpWins == 0)
        assertTrue(reset.save.pvpRating == 1000)
        assertTrue(reset.save.starsByRegion.isEmpty())
    }
}
