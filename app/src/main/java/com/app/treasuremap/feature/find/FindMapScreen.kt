package com.app.treasuremap.feature.find

import androidx.compose.runtime.Composable
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.PlaceholderScreen

/**
 * 地图找宝页（当前是占位壳）。
 *
 * 待实现：用 ui/components 里的 AmapView 展示地图，以当前位置为中心打点，
 * focusId 非空时聚焦到该宝藏。路线规划不做。
 */
@Composable
fun FindMapScreen(deps: AppDependencies, focusId: String?) {
    PlaceholderScreen(
        title = "地图找宝",
        owner = "【C 负责】feature/find/FindMapScreen.kt",
        onBack = { deps.navigator.back() },
        detail = focusId?.let { "聚焦宝藏：$it" } ?: "以当前位置为中心展示宝藏点位",
    )
}
