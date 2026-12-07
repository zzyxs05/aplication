package com.app.treasuremap.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.SectionTitle
import com.app.treasuremap.ui.components.SettingRow
import kotlinx.coroutines.flow.flowOf

/** 「我的」页：身份卡片 + 消息 / 足迹 / 成就 / 设置入口 */
@Composable
fun ProfileScreen(deps: AppDependencies) {

    val nav = deps.navigator
    val context = LocalContext.current

    var userId by remember { mutableStateOf<String?>(null) }
    val achievementStore = remember { AchievementStore(context) }
    var unlocked by remember { mutableStateOf<Set<Achievement>>(emptySet()) }
    var freshUnlock by remember { mutableStateOf<Achievement?>(null) }
    var showAchievements by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val me = deps.userRepository.currentUser()
        userId = me
        if (me != null) {
            val achieved = evaluateAchievements(loadFindHistory(deps, me))
            unlocked = achieved.toSet()
            achievementStore.record(me, achieved, System.currentTimeMillis())
                .firstOrNull()
                ?.let { freshUnlock = it }
        }
    }

    val unreadFlow = remember(userId) {
        val id = userId
        if (id == null) flowOf(0) else deps.notifyRepository.observeUnreadCount(id)
    }
    val unread by unreadFlow.collectAsState(initial = 0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 28.dp),
    ) {
        IdentityCard(userId = userId)

        Spacer(Modifier.height(26.dp))
        SectionTitle(text = "账户")
        Spacer(Modifier.height(10.dp))

        SettingRow(
            emoji = "🔔",
            title = "我的消息",
            subtitle = "我埋的宝藏被人找到时通知我",
            trailing = if (unread > 0) "$unread 条未读" else null,
            onClick = { nav.toNotifyList() },
        )

        Spacer(Modifier.height(10.dp))
        SettingRow(
            emoji = "👣",
            title = "我的足迹",
            subtitle = "我埋过的、我找到的，按时间回看",
            onClick = { nav.toFootprint() },
        )

        Spacer(Modifier.height(10.dp))
        SettingRow(
            emoji = "🏅",
            title = "我的成就",
            subtitle = "已解锁 ${unlocked.size} 项寻宝成就",
            trailing = if (freshUnlock != null) "NEW" else null,
            onClick = {
                freshUnlock = null
                showAchievements = true
            },
        )

        Spacer(Modifier.height(26.dp))
        SectionTitle(text = "通用")
        Spacer(Modifier.height(10.dp))
        SettingRow(
            emoji = "⚙️",
            title = "设置",
            subtitle = "账号与关于",
            onClick = { nav.toSettings() },
        )
    }

    if (showAchievements) {
        AchievementDialog(
            unlocked = unlocked,
            store = achievementStore,
            userId = userId.orEmpty(),
            onDismiss = { showAchievements = false },
        )
    }
}

/** 身份卡片：头像首字母 + ID */
@Composable
private fun IdentityCard(userId: String?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = userId?.take(1)?.uppercase() ?: "?",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(Modifier.width(18.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = userId ?: "未登录",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
