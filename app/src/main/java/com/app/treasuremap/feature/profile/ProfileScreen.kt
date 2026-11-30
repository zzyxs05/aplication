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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.SectionTitle
import com.app.treasuremap.ui.components.SettingRow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** 「我的」页：身份卡片 + 消息入口 + 版本信息 + 退出登录 */
@Composable
fun ProfileScreen(deps: AppDependencies) {

    val nav = deps.navigator
    val scope = rememberCoroutineScope()

    var userId by remember { mutableStateOf<String?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        userId = deps.userRepository.currentUser()
    }

    val unreadFlow = remember(userId) {
        val id = userId
        if (id == null) flowOf(0) else deps.notifyRepository.observeUnreadCount(id)
    }
    val unread by unreadFlow.collectAsState(initial = 0)

    Column(modifier = Modifier.fillMaxSize()) {

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp),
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

            Spacer(Modifier.height(26.dp))
            SectionTitle(text = "关于")
            Spacer(Modifier.height(10.dp))

            SettingRow(
                emoji = "📦",
                title = "版本",
                subtitle = "藏宝图 v1.0 · 课程作业",
            )
        }

        // 退出登录固定在页面最底部
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 20.dp),
        ) {
            Button(
                onClick = { confirmLogout = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(
                    text = "退出登录",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("退出登录？") },
            text = { Text("退出后需要重新用 ID 和密码登录。你的 ID 会留在本机，下次自动填上。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        // logout 是 suspend 的（要清 token 并把客户端退回匿名身份）
                        scope.launch {
                            deps.userRepository.logout()
                            nav.toAuth()
                        }
                    },
                ) { Text("退出", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("取消") }
            },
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
