package com.app.treasuremap.feature.bury

import androidx.compose.runtime.Composable
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.ui.components.PlaceholderScreen

/**
 * 埋宝藏页（当前是占位壳）。
 *
 * 待实现：定位取 deps.locationProvider.currentLocation()，失败时允许地图手动选点；
 * 照片走 deps.imageStore；保存走 deps.treasureRepository.bury()；
 * 附近已有宝藏时先用 findNearby 弹确认框。
 *
 * @param initialPoint 非空表示"再埋一个"，以该坐标作为初始值（用户仍可改）
 */
@Composable
fun BuryScreen(deps: AppDependencies, initialPoint: GeoPoint?) {
    PlaceholderScreen(
        title = "埋宝藏",
        owner = "【B 负责】feature/bury/BuryScreen.kt",
        onBack = { deps.navigator.back() },
        detail = initialPoint
            ?.let { "带坐标进入：%.5f, %.5f —— 计入该地点的第 n 次".format(it.lat, it.lng) }
            ?: "普通埋藏：取当前定位",
    )
}
