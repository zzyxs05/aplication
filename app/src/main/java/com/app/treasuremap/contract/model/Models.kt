package com.app.treasuremap.contract.model

/** 全项目统一的地理坐标（避免到处传裸 Double 时把经纬度写反） */
data class GeoPoint(
    val lat: Double,
    val lng: Double,
)

/**
 * 一条宝藏（= 一次埋藏行为）。
 *
 * 找到状态是全局的：任何人标记后，这条宝藏对所有人都沉底。
 */
data class Treasure(
    val id: String,
    val point: GeoPoint,
    /** "同一地点"的分组键。同一 spotKey 下的宝藏共享同一个 ordinal 序列 */
    val spotKey: String,
    /** 该地点的第 n 次埋藏，从 1 开始 */
    val ordinalInSpot: Int,
    /** 宝藏名字；旧数据可能为空串 */
    val name: String,
    /** 留言 */
    val message: String,
    /** 图片引用列表（云端 URL）；空列表 = 无图。第一张兼容旧的 photo_url 列 */
    val photoUrls: List<String> = emptyList(),
    val createdAt: Long,
    /** 埋藏者 ID */
    val createdBy: String,
    /** 匿名埋藏：UI 一律显示"神秘人"，不展示 createdBy */
    val anonymous: Boolean,
    /** 谁找到的；null = 尚未被找到 */
    val foundBy: String? = null,
    /** 找到时间；null = 未找到 */
    val foundAt: Long? = null,
    /** 找到者留下的"到此一游"留言；null = 没留 */
    val findNote: String? = null,
    /**
     * 埋藏者给下一位留的线索，埋的时候可选填；null = 没藏。
     * 内容只在本条被找到之后才对外可见，用来指引接龙链的下一环。
     */
    val clue: String? = null,
) {
    /** 由 foundBy 推导，不单独存储 */
    val status: TreasureStatus
        get() = if (foundBy == null) TreasureStatus.AVAILABLE else TreasureStatus.FOUND

    /** 展示用名字：匿名则隐藏真实 ID */
    val displayCreator: String
        get() = if (anonymous) "神秘人" else createdBy
}

enum class TreasureStatus { AVAILABLE, FOUND }

/** 排行榜一行：按用户聚合的埋藏数或找到数 */
data class LeaderboardEntry(
    val userId: String,
    val count: Int,
)

/** 列表用：宝藏 + 距离，UI 直接消费 */
data class TreasureListItem(
    val treasure: Treasure,
    val distanceMeters: Double,
)

/** 埋藏入参 */
data class BuryInput(
    val point: GeoPoint,
    val name: String,
    val message: String,
    /** 已上传到云端的图片 URL，至少一张 */
    val photoUrls: List<String>,
    val anonymous: Boolean,
    /** 可选：给下一位留下的线索；null / 空白 = 不藏线索 */
    val clue: String? = null,
)

/** 消息中心一条：我埋的宝藏被谁挖了 */
data class FindNotification(
    val treasureId: String,
    /** 宝藏名字；旧数据可能为空串 */
    val treasureName: String,
    /** 留言摘要，直接展示用 */
    val treasureMessage: String,
    /** 挖到的人 */
    val finderId: String,
    val foundAt: Long,
    val read: Boolean,
)
