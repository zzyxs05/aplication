package com.app.treasuremap.contract

import com.app.treasuremap.contract.model.BuryInput
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.LeaderboardEntry
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureListItem
import kotlinx.coroutines.flow.Flow

/**
 * 宝藏数据访问。
 *
 * 列表排序规则：AVAILABLE 在前、FOUND 沉底，同组内按距离升序。
 */
interface TreasureRepository {

    /** 按上述规则返回列表；center 为当前用户位置 */
    suspend fun listSortedByDistance(center: GeoPoint): List<TreasureListItem>

    suspend fun getById(id: String): Treasure?

    /**
     * 埋一个宝藏，返回新 id。
     * 同地点的宝藏共享同一个 spotKey；ordinalInSpot = 该地点已有宝藏数 + 1。
     */
    suspend fun bury(input: BuryInput): String

    /** 标记为已找到（全局状态），同时写入 foundBy = 当前用户与 foundAt */
    suspend fun markFound(id: String, foundAt: Long = System.currentTimeMillis())

    /** 半径内已有的宝藏，供埋藏前"是同一个地方吗？"确认弹窗使用 */
    suspend fun findNearby(point: GeoPoint, radiusMeters: Double): List<Treasure>

    /** 我埋过的宝藏，按埋藏时间倒序 */
    suspend fun listBuriedBy(userId: String): List<Treasure>

    /** 我找到的宝藏，按找到时间倒序 */
    suspend fun listFoundBy(userId: String): List<Treasure>

    /** 同一地点（同一个 spotKey）的全部宝藏，按埋藏时间升序 */
    suspend fun listBySpot(spotKey: String): List<Treasure>

    /**
     * 找到后留言。
     *
     * 只有该宝藏的找到者能写；重复调用覆盖上一条。空白内容视为未填写，直接忽略。
     */
    suspend fun addFindNote(id: String, note: String)

    /** 找到榜：按找到者聚合，返回前 limit 名；并列时按 userId 字典序 */
    suspend fun foundLeaderboard(limit: Int = 10): List<LeaderboardEntry>

    /** 埋藏榜：按埋藏者聚合，返回前 limit 名；并列时按 userId 字典序 */
    suspend fun buriedLeaderboard(limit: Int = 10): List<LeaderboardEntry>

    /** 数据变化流，供列表自动刷新。埋藏 / 找到后应触发一次 */
    fun observeChanges(): Flow<Unit>
}
