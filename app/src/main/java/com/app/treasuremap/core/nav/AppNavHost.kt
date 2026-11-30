package com.app.treasuremap.core.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.Screen
import com.app.treasuremap.feature.auth.AuthScreen
import com.app.treasuremap.feature.bury.BuryScreen
import com.app.treasuremap.feature.find.FindListScreen
import com.app.treasuremap.feature.find.FindMapScreen
import com.app.treasuremap.feature.find.TreasureDetailScreen
import com.app.treasuremap.feature.footprint.FootprintScreen
import com.app.treasuremap.feature.guide.ProximityGuideScreen
import com.app.treasuremap.feature.main.MainScaffold
import com.app.treasuremap.feature.main.MainTab
import com.app.treasuremap.feature.notify.NotifyScreen

/** 按当前路由渲染对应页面 */
@Composable
fun AppNavHost(deps: AppDependencies, router: AppRouter) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    when (val screen = router.current) {
        Screen.Auth -> AuthScreen(deps)
        Screen.Home -> MainScaffold(
            deps = deps,
            tab = MainTab.entries[tabIndex],
            onTabChange = { tabIndex = it.ordinal },
        )
        is Screen.Bury -> BuryScreen(deps, screen.point)
        Screen.FindList -> FindListScreen(deps)
        is Screen.TreasureDetail -> TreasureDetailScreen(deps, screen.treasureId)
        is Screen.FindMap -> FindMapScreen(deps, screen.focusId)
        Screen.Notify -> NotifyScreen(deps)
        is Screen.Proximity -> ProximityGuideScreen(deps, screen.treasureId)
        Screen.Footprint -> FootprintScreen(deps)
    }
}
