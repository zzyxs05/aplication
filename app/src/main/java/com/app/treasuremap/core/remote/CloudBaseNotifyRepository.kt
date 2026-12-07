package com.app.treasuremap.core.remote

import com.app.treasuremap.contract.NotifyRepository
import com.app.treasuremap.contract.model.FindNotification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * 消息通知实现：没有独立的通知表，数据由 treasures 的 found_by / found_at / read_at 推导。
 *
 * 被挖过 = created_by 是我且 found_by 非空；未读 = 在此基础上 read_at 为空。
 */
class CloudBaseNotifyRepository(
    private val api: TreasureApi,
) : NotifyRepository {

    private val changes = MutableStateFlow(0L)

    override suspend fun listForOwner(userId: String): List<FindNotification> =
        api.listAll()
            .filter { it.createdBy == userId && it.foundBy != null }
            .sortedByDescending { it.foundAt ?: 0L }
            .map { row ->
                FindNotification(
                    treasureId = row.id,
                    treasureName = row.name.orEmpty(),
                    treasureMessage = row.message,
                    finderId = row.foundBy.orEmpty(),
                    foundAt = row.foundAt ?: 0L,
                    read = row.readAt != null,
                )
            }

    override suspend fun markAllRead(userId: String) {
        api.markAllRead(userId)
        changes.value++
    }

    /**
     * StateFlow 的 map 会先发一次当前值，所以首页红点能立刻拿到初始数。
     *
     * 查询失败时按 0 处理：这一路是界面直接收集的，异常冒出去会把收集协程带崩。
     */
    override fun observeUnreadCount(userId: String): Flow<Int> =
        changes.map {
            runCatching { api.listAll() }.getOrDefault(emptyList()).count { row ->
                row.createdBy == userId && row.foundBy != null && row.readAt == null
            }
        }
}
