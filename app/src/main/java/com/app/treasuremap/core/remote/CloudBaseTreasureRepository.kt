package com.app.treasuremap.core.remote

import com.app.treasuremap.contract.TreasureRepository
import com.app.treasuremap.contract.model.BuryInput
import com.app.treasuremap.contract.model.GeoPoint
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
            message = input.message,
            photoRef = input.photoRef,
            createdAt = System.currentTimeMillis(),
            createdBy = currentUserId() ?: "unknown",
            anonymous = input.anonymous,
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

    override fun observeChanges(): Flow<Unit> = changes.map { Unit }
}
