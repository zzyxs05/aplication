package com.app.treasuremap

import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.feature.find.buildChain
import com.app.treasuremap.feature.find.ringLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindChainTest {

    private fun link(
        id: String,
        ordinal: Int,
        foundBy: String? = null,
        clue: String? = null,
    ) = Treasure(
        id = id,
        point = GeoPoint(25.04, 102.70),
        spotKey = "spot-a",
        ordinalInSpot = ordinal,
        name = id,
        message = "",
        createdAt = ordinal.toLong(),
        createdBy = "alice",
        anonymous = false,
        foundBy = foundBy,
        clue = clue,
    )

    @Test
    fun emptySpot_buildsEmptyChain() {
        assertTrue(buildChain(emptyList()).isEmpty())
    }

    @Test
    fun chain_isOrderedByOrdinal_regardlessOfInputOrder() {
        val chain = buildChain(listOf(link("c", 3), link("a", 1), link("b", 2)))
        assertEquals(listOf("a", "b", "c"), chain.map { it.treasure.id })
        assertEquals(listOf(1, 2, 3), chain.map { it.ring })
        assertEquals(listOf(3, 3, 3), chain.map { it.total })
    }

    @Test
    fun unlock_requiresPreviousRingFound() {
        val chain = buildChain(
            listOf(
                link("t1", 1, foundBy = "bob", clue = "老槐树下"),
                link("t2", 2, foundBy = null, clue = "石凳下面"),
                link("t3", 3, foundBy = null),
            ),
        )
        // 第 1 环：天然解锁，已找到，线索可见
        assertTrue(chain[0].unlocked)
        assertEquals("老槐树下", chain[0].clue)
        assertFalse(chain[0].sealedClue)
        // 第 2 环：上一环已找到 → 解锁；但本条未找到，线索只封存不给内容
        assertTrue(chain[1].unlocked)
        assertNull(chain[1].clue)
        assertTrue(chain[1].sealedClue)
        // 第 3 环：上一环未找到 → 未解锁；没有线索
        assertFalse(chain[2].unlocked)
        assertNull(chain[2].clue)
        assertFalse(chain[2].sealedClue)
    }

    @Test
    fun unfoundFirstRing_locksFollowingRings() {
        val chain = buildChain(
            listOf(
                link("t1", 1, foundBy = null, clue = "树下"),
                link("t2", 2, foundBy = null),
            ),
        )
        assertTrue(chain[0].unlocked)
        assertNull(chain[0].clue)
        assertTrue(chain[0].sealedClue)
        assertFalse(chain[1].unlocked)
    }

    @Test
    fun blankClue_isTreatedAsNoClue() {
        val chain = buildChain(listOf(link("t1", 1, clue = "   ")))
        assertNull(chain[0].clue)
        assertFalse(chain[0].sealedClue)
    }

    @Test
    fun ringLabel_listsPositionAndTotal() {
        val chain = buildChain(listOf(link("t1", 1), link("t2", 2), link("t3", 3)))
        assertEquals("第 2 / 3 环", chain[1].ringLabel())
    }
}
