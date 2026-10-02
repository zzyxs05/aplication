package com.app.treasuremap.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.ui.components.EmojiBadge
import com.app.treasuremap.ui.components.SectionTitle

/**
 * 首页：埋宝藏 / 找宝藏两个入口。
 * 消息与退出登录在「我的」页，这里不放。
 */
@Composable
fun HomeScreen(deps: AppDependencies) {

    val nav = deps.navigator
    var userId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        userId = deps.userRepository.currentUser()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 28.dp),
    ) {
        HeroHeader(userId = userId)

        Spacer(Modifier.height(28.dp))

        SectionTitle(text = "开始探索")
        Spacer(Modifier.height(12.dp))

        EntryCard(
            emoji = "📍",
            title = "埋宝藏",
            subtitle = "记下一个位置、一张照片、一句话",
            badgeColor = MaterialTheme.colorScheme.primaryContainer,
            onClick = { nav.toBury() },
        )
        Spacer(Modifier.height(12.dp))
        EntryCard(
            emoji = "🔍",
            title = "找宝藏",
            subtitle = "按距离看看附近有什么",
            badgeColor = MaterialTheme.colorScheme.secondaryContainer,
            onClick = { nav.toFindList() },
        )
    }
}

/** 顶部渐变头图：App 名 + 当前 ID */
@Composable
private fun HeroHeader(userId: String?) {
    val onHero = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                    )
                )
            )
            .padding(24.dp),
    ) {
        Column {
            Text(text = "🗺️", fontSize = 32.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "藏宝图",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = onHero,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "把秘密留在某个地方，等别人来找",
                style = MaterialTheme.typography.bodyMedium,
                color = onHero.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(onHero.copy(alpha = 0.18f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = if (userId != null) "ID · $userId" else "未登录",
                    style = MaterialTheme.typography.labelLarge,
                    color = onHero,
                )
            }
        }
    }
}

/** 首页主入口卡片 */
@Composable
private fun EntryCard(
    emoji: String,
    title: String,
    subtitle: String,
    badgeColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EmojiBadge(emoji = emoji, containerColor = badgeColor, size = 50.dp)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "›",
                fontSize = 22.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
