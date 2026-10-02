package com.app.treasuremap.feature.find

import androidx.compose.runtime.Composable
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.PlaceholderScreen

/**
 * 宝藏详情页（当前是占位壳）。
 *
 * 待实现：数据取 deps.treasureRepository.getById()；"我已找到"调 markFound()；
 * 之后弹窗二选一 —— "再埋一个"带上该宝藏坐标（不重新定位），或直接返回。
 */
@Composable
fun TreasureDetailScreen(deps: AppDependencies, treasureId: String) {
    PlaceholderScreen(
        title = "宝藏详情",
        owner = "【C 负责】feature/find/TreasureDetailScreen.kt",
        onBack = { deps.navigator.back() },
        detail = "treasureId = $treasureId",
    )
}
