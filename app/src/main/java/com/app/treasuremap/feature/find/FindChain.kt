package com.app.treasuremap.feature.find

import com.app.treasuremap.contract.model.Treasure

/**
 * 寻宝接龙：同一个地点（同一 spotKey）的多次埋藏按先后串成一条链，
 * 第 n 环要等第 n-1 环被找到之后才解锁。
 *
 * 数据侧不新增字段：链的顺序直接用既有的 spotKey + ordinalInSpot 表达，
 * 线索取上一环的留言（埋藏者写下的那句话），所以契约不用动。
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
    /** 线索 = 上一环的留言；首环或尚未解锁时为 null */
    val clue: String?,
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
        val clue = if (index > 0 && unlocked) ordered[index - 1].message else null
        previousFound = item.foundBy != null
        ChainLink(
            treasure = item,
            ring = index + 1,
            total = total,
            unlocked = unlocked,
            clue = clue,
        )
    }
}

/** 当前这条在链上的位置；找不到时返回 null */
internal fun ChainLink.ringLabel(): String = "第 $ring / $total 环"
