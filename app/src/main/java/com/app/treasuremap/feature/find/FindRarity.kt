package com.app.treasuremap.feature.find

import com.app.treasuremap.contract.model.Treasure

/** 埋下超过这个天数仍未被找到，算稀有宝藏 */
internal const val RARE_AFTER_DAYS = 30

internal const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

/** 稀有：尚未被找到，且埋下后已超过 RARE_AFTER_DAYS 天 */
internal fun isRareTreasure(treasure: Treasure, now: Long = System.currentTimeMillis()): Boolean =
    treasure.foundBy == null && now - treasure.createdAt >= RARE_AFTER_DAYS * MILLIS_PER_DAY

/** 从埋下到 until（默认现在）之间的整日数 */
internal fun daysSince(treasure: Treasure, until: Long = System.currentTimeMillis()): Long {
    val elapsed = until - treasure.createdAt
    return if (elapsed <= 0L) 0L else elapsed / MILLIS_PER_DAY
}

/**
 * 首发现：一条宝藏只会被找到一次，找到它的人就是首发现者。
 * 只由 foundBy 是否为空判断，不依赖额外字段。
 */
internal fun isFirstFinder(treasure: Treasure): Boolean = treasure.foundBy != null
