package com.app.treasuremap.core.nav

import androidx.compose.runtime.mutableStateListOf
import com.app.treasuremap.contract.AppNavigator
import com.app.treasuremap.contract.Screen
import com.app.treasuremap.contract.model.GeoPoint

/**
 * 导航栈。
 */
class AppRouter(initial: Screen = Screen.Auth) {

    private val stack = mutableStateListOf(initial)

    val current: Screen get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop() {
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    fun resetTo(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }
}

/** [AppNavigator] 的实现，直接操作导航栈 */
class AppNavigatorImpl(private val router: AppRouter) : AppNavigator {

    override fun toAuth() = router.resetTo(Screen.Auth)

    override fun toHome() = router.resetTo(Screen.Home)

    override fun toBury(point: GeoPoint?) = router.push(Screen.Bury(point))

    override fun toFindList() = router.push(Screen.FindList)

    override fun toTreasureDetail(id: String) = router.push(Screen.TreasureDetail(id))

    override fun toFindMap(focusId: String?) = router.push(Screen.FindMap(focusId))

    override fun toNotifyList() = router.push(Screen.Notify)

    override fun toProximity(treasureId: String) = router.push(Screen.Proximity(treasureId))

    override fun toFootprint() = router.push(Screen.Footprint)

    override fun toSettings() = router.push(Screen.Settings)

    override fun back() {
        router.pop()
    }
}
