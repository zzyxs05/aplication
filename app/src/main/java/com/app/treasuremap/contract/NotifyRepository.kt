package com.app.treasuremap.contract

import com.app.treasuremap.contract.model.FindNotification
import kotlinx.coroutines.flow.Flow

/**
 * 消息通知：我埋的宝藏被别人挖了。
 *
 * 只在 App 内展示，不做系统推送；数据由 treasures 的 found_by / found_at / read_at 推导。
 */
interface NotifyRepository {

    /** 我埋的宝藏被谁挖了，按时间倒序 */
    suspend fun listForOwner(userId: String): List<FindNotification>

    /** 回填 read_at */
    suspend fun markAllRead(userId: String)

    /** 未读数，用于首页铃铛红点 */
    fun observeUnreadCount(userId: String): Flow<Int>
}
