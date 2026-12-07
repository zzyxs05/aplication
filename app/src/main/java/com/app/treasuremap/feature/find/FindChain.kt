package com.app.treasuremap.feature.find

import com.app.treasuremap.contract.model.Treasure

/**
 * 寻宝接龙：同一个地点（同一 spotKey）的多次埋藏按先后串成一条链，
 * 第 n 环要等第 n-1 环被找到之后才解锁。
 *
 * 链的顺序用既有的 spotKey + ordinalInSpot 表达；线索是埋藏时可选填的
 * [Treasure.clue]，属于本条宝藏，本条被找到之后才对下一位可见。
 */
internal data class ChainLink(
    /** 环上的这条宝藏 */
    val treasure: Treasure,
    /** 第几环，从 1 开始 */
    val ring: Int,
    /** 这条链一共几环 */
    val total: Int,
    /** 是否已解锁：首环天然解锁，其后每环要求上一环已被找到 */
    val unlocked: Boolean,
    /** 本条藏给下一位的线索；本条尚未被找到时为 null（内容保密） */
    val clue: String?,
    /** 本条藏了线索但还没被找到：只能提示"里面藏着线索"，不给内容 */
    val sealedClue: Boolean,
)

/**
 * 把同一地点的宝藏串成接龙链。
 *
 * @param spotTreasures 同一 spotKey 下的全部宝藏（顺序不限，内部按 ordinalInSpot 排）
 */
internal fun buildChain(spotTreasures: List<Treasure>): List<ChainLink> {
    val ordered = spotTreasures.sortedWith(
        compareBy<Treasure> { it.ordinalInSpot }.thenBy { it.createdAt },
    )
    val total = ordered.size
    var previousFound = true
    return ordered.mapIndexed { index, item ->
        val unlocked = index == 0 || previousFound
        val rawClue = item.clue?.takeIf { it.isNotBlank() }
        val found = item.foundBy != null
        previousFound = found
        ChainLink(
            treasure = item,
            ring = index + 1,
            total = total,
            unlocked = unlocked,
            clue = rawClue?.takeIf { found },
            sealedClue = rawClue != null && !found,
        )
    }
}

/** 当前这条在链上的位置；找不到时返回 null */
internal fun ChainLink.ringLabel(): String = "第 $ring / $total 环"
