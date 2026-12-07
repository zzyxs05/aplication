package com.app.treasuremap.core.remote

import com.app.treasuremap.contract.TreasureRepository
import com.app.treasuremap.contract.model.BuryInput
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.LeaderboardEntry
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureListItem
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.core.util.SAME_SPOT_RADIUS_M
import com.app.treasuremap.core.util.haversineMeters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * 宝藏数据访问的真实实现。
 *
 * currentUserId 用 lambda 传入，避免与 UserRepository 形成循环依赖。
 */
class CloudBaseTreasureRepository(
    private val api: TreasureApi,
    private val currentUserId: () -> String?,
) : TreasureRepository {

    private val changes = MutableStateFlow(0L)

    override suspend fun listSortedByDistance(center: GeoPoint): List<TreasureListItem> =
        api.listAll()
            .map { it.toDomain() }
            .map { TreasureListItem(it, haversineMeters(center, it.point)) }
            .sortedWith(
                compareBy(
                    // AVAILABLE 在前，FOUND 沉底（全局状态）
                    { it.treasure.status != TreasureStatus.AVAILABLE },
                    { it.distanceMeters },
                )
            )

    override suspend fun getById(id: String): Treasure? = api.getById(id)?.toDomain()

    override suspend fun bury(input: BuryInput): String {
        val all = api.listAll().map { it.toDomain() }
        val sameSpot = all.filter { haversineMeters(it.point, input.point) <= SAME_SPOT_RADIUS_M }

        val treasure = Treasure(
            id = UUID.randomUUID().toString(),
            point = input.point,
            spotKey = sameSpot.firstOrNull()?.spotKey
                ?: "spot-${UUID.randomUUID().toString().take(8)}",
            ordinalInSpot = sameSpot.size + 1,
            name = input.name,
            message = input.message,
            photoUrls = input.photoUrls,
            createdAt = System.currentTimeMillis(),
            createdBy = currentUserId() ?: "unknown",
            anonymous = input.anonymous,
            clue = input.clue?.trim()?.takeIf { it.isNotEmpty() },
        )

        api.insert(treasure.toRow())
        changes.value++
        return treasure.id
    }

    override suspend fun markFound(id: String, foundAt: Long) {
        api.markFound(id, foundBy = currentUserId() ?: "unknown", foundAt = foundAt)
        changes.value++
    }

    override suspend fun findNearby(point: GeoPoint, radiusMeters: Double): List<Treasure> =
        api.listAll()
            .map { it.toDomain() }
            .filter { haversineMeters(it.point, point) <= radiusMeters }

    override suspend fun listBuriedBy(userId: String): List<Treasure> =
        api.listAll()
            .map { it.toDomain() }
            .filter { it.createdBy == userId }
            .sortedByDescending { it.createdAt }

    override suspend fun listFoundBy(userId: String): List<Treasure> =
        api.listAll()
            .map { it.toDomain() }
            .filter { it.foundBy == userId }
            .sortedByDescending { it.foundAt ?: 0L }

    override suspend fun listBySpot(spotKey: String): List<Treasure> =
        api.listAll()
            .map { it.toDomain() }
            .filter { it.spotKey == spotKey }
            .sortedBy { it.createdAt }

    /**
     * 服务端无法校验"只有找到者能留言"（PATCH 条件里带不了业务身份），
     * 所以先本地读一次确认归属，再写。
     */
    override suspend fun addFindNote(id: String, note: String) {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return

        val row = api.getById(id) ?: return
        if (row.foundBy == null || row.foundBy != currentUserId()) return

        api.updateFindNote(id, trimmed)
        changes.value++
    }

    override suspend fun foundLeaderboard(limit: Int): List<LeaderboardEntry> =
        api.listAll()
            .mapNotNull { it.foundBy }
            .groupingBy { it }.eachCount()
            .toLeaderboard(limit)

    override suspend fun buriedLeaderboard(limit: Int): List<LeaderboardEntry> =
        api.listAll()
            .groupingBy { it.createdBy }.eachCount()
            .toLeaderboard(limit)

    override fun observeChanges(): Flow<Unit> = changes.map { Unit }
}

/** 计数降序、并列按 userId 字典序，取前 limit 名 */
private fun Map<String, Int>.toLeaderboard(limit: Int): List<LeaderboardEntry> =
    entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
        .thenBy { it.key })
        .take(limit)
        .map { LeaderboardEntry(it.key, it.value) }
