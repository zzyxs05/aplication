package com.app.treasuremap.feature.find

import androidx.compose.runtime.Composable
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.PlaceholderScreen

/**
 * 找宝藏列表页（当前是占位壳）。
 *
 * 待实现：数据取 deps.treasureRepository.listSortedByDistance(center)，排序与沉底由
 * repository 保证，UI 不再自己排；匿名宝藏显示"神秘人"；ordinalInSpot > 1 显示
 * "第 n 次"徽章；点击进详情调 deps.navigator.toTreasureDetail(id)。
 */
@Composable
fun FindListScreen(deps: AppDependencies) {
    PlaceholderScreen(
        title = "找宝藏",
        owner = "【C 负责】feature/find/FindListScreen.kt",
        onBack = { deps.navigator.back() },
        detail = "按距离排序；已找到的沉底",
    )
}
