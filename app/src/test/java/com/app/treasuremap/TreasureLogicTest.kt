package com.app.treasuremap

import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.feature.find.MILLIS_PER_DAY
import com.app.treasuremap.feature.find.daysSince
import com.app.treasuremap.feature.find.isFirstFinder
import com.app.treasuremap.feature.find.isRareTreasure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreasureLogicTest {

    private val now = 1_800_000_000_000L

    private fun treasure(
        id: String = "t1",
        createdAt: Long = now,
        createdBy: String = "alice",
        anonymous: Boolean = false,
        foundBy: String? = null,
        foundAt: Long? = null,
        clue: String? = null,
        ordinalInSpot: Int = 1,
    ) = Treasure(
        id = id,
        point = GeoPoint(25.04, 102.70),
        spotKey = "spot-a",
        ordinalInSpot = ordinalInSpot,
        name = "旧书",
        message = "留下你的名字",
        createdAt = createdAt,
        createdBy = createdBy,
        anonymous = anonymous,
        foundBy = foundBy,
        foundAt = foundAt,
        clue = clue,
    )

    @Test
    fun status_isDerivedFromFoundBy() {
        assertEquals(TreasureStatus.AVAILABLE, treasure(foundBy = null).status)
        assertEquals(TreasureStatus.FOUND, treasure(foundBy = "bob", foundAt = now).status)
    }

    @Test
    fun displayCreator_hidesRealIdWhenAnonymous() {
        assertEquals("alice", treasure(anonymous = false).displayCreator)
        assertEquals("神秘人", treasure(anonymous = true).displayCreator)
    }

    @Test
    fun rareRequiresUnfoundAndAtLeastThirtyDays() {
        val thirtyDaysAgo = now - 30 * MILLIS_PER_DAY
        assertTrue(isRareTreasure(treasure(createdAt = thirtyDaysAgo), now))
        assertFalse(isRareTreasure(treasure(createdAt = now - 29 * MILLIS_PER_DAY), now))
        assertFalse(
            isRareTreasure(
                treasure(createdAt = thirtyDaysAgo, foundBy = "bob", foundAt = now),
                now,
            ),
        )
    }

    @Test
    fun daysSince_countsWholeDaysAndClampsToZero() {
        assertEquals(0L, daysSince(treasure(createdAt = now + 5 * MILLIS_PER_DAY), now))
        assertEquals(0L, daysSince(treasure(createdAt = now - MILLIS_PER_DAY + 1), now))
        assertEquals(2L, daysSince(treasure(createdAt = now - 2 * MILLIS_PER_DAY - 500), now))
    }

    @Test
    fun firstFinder_isDefinedByFoundByPresence() {
        assertFalse(isFirstFinder(treasure(foundBy = null)))
        assertTrue(isFirstFinder(treasure(foundBy = "bob", foundAt = now)))
    }
}
