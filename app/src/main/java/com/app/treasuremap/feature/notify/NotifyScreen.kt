package com.app.treasuremap.feature.notify

import androidx.compose.runtime.Composable
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.PlaceholderScreen

/**
 * 消息中心页（当前是占位壳）。
 *
 * 待实现：列表取 deps.notifyRepository.listForOwner(userId)，进入即调 markAllRead(userId)；
 * 每行格式"你的宝藏被 <ID> 找到了 · 3 分钟前"。
 */
@Composable
fun NotifyScreen(deps: AppDependencies) {
    PlaceholderScreen(
        title = "消息中心",
        owner = "【B 负责】feature/notify/NotifyScreen.kt",
        onBack = { deps.navigator.back() },
        detail = "我埋的宝藏被谁挖了。数据来自 treasures.found_by / read_at",
    )
}
