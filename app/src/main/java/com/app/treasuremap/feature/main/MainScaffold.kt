package com.app.treasuremap.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.feature.home.HomeScreen
import com.app.treasuremap.feature.profile.ProfileScreen

/** 底部导航的两个 tab */
enum class MainTab(val label: String, val emoji: String) {
    HOME("首页", "🏠"),
    PROFILE("我的", "👤"),
}

/**
 * 主界面外壳：底部导航 + 内容区。
 *
 * 埋 / 找 / 详情 / 消息都是 push 上去的独立页面，不在底部导航里。
 * tab 状态由调用方持有：本组件在 push 子页面时会离开组合，状态放这里会被重置。
 */
@Composable
fun MainScaffold(
    deps: AppDependencies,
    tab: MainTab,
    onTabChange: (MainTab) -> Unit,
) {
    BackHandler(enabled = tab != MainTab.HOME) {
        onTabChange(MainTab.HOME)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                MainTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = item == tab,
                        onClick = { onTabChange(item) },
                        icon = { Text(text = item.emoji, fontSize = 20.sp) },
                        label = { Text(text = item.label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            when (tab) {
                MainTab.HOME -> HomeScreen(deps)
                MainTab.PROFILE -> ProfileScreen(deps)
            }
        }
    }
}
