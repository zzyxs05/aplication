package com.app.treasuremap.feature.find

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * 宝藏详情页：展示大图、完整留言、距离与埋藏者，提供"我已找到"流程。
 *
 * 找到后二选一：带原宝藏坐标"再埋一个"，或标记后直接返回列表。
 * FOUND 状态下不可再次标记。
 */
@Composable
fun TreasureDetailScreen(deps: AppDependencies, treasureId: String) {
    val scope = rememberCoroutineScope()
    var treasure by remember(treasureId) { mutableStateOf<Treasure?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var distance by remember { mutableStateOf<Double?>(null) }
    var showFoundDialog by remember { mutableStateOf(false) }
    var marking by remember { mutableStateOf(false) }

    LaunchedEffect(treasureId) {
        val t = runCatching { deps.treasureRepository.getById(treasureId) }.getOrNull()
        treasure = t
        loaded = true
        if (t != null) {
            val p = runCatching { deps.locationProvider.currentLocation() }.getOrNull()
            distance = p?.let { haversineMeters(it, t.point) }
        }
    }

    val t = treasure
    if (!loaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "加载中…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    if (t == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "🕳️", fontSize = 40.sp)
            Spacer(Modifier.height(14.dp))
            Text(text = "没有找到这个宝藏，它可能已被删除", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(18.dp))
            Button(onClick = { deps.navigator.back() }) { Text("返回") }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { deps.navigator.back() }) { Text("←") }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "宝藏详情",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (t.status == TreasureStatus.FOUND) "已被找到" else "还等着你来发现",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (t.ordinalInSpot > 1) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "第 ${t.ordinalInSpot} 次",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(260.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                TreasurePhoto(
                    photoRef = t.photoRef,
                    deps = deps,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "留言",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(text = t.message, style = MaterialTheme.typography.bodyLarge)

            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    InfoRow("📏 距离", distance?.let { formatDistance(it) } ?: "未知")
                    InfoRow("🧑 埋藏者", t.displayCreator)
                    InfoRow("📅 埋藏时间", formatTime(t.createdAt))
                    InfoRow(
                        "🏁 状态",
                        if (t.status == TreasureStatus.FOUND) "已找到" else "等待发现",
                    )
                    if (t.foundBy != null) {
                        InfoRow("🙋 找到者", t.foundBy)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                enabled = t.status == TreasureStatus.AVAILABLE && !marking,
                onClick = { showFoundDialog = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = when {
                        marking -> "标记中…"
                        t.status == TreasureStatus.FOUND -> "已被找到"
                        else -> "✅ 我已找到"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showFoundDialog) {
        AlertDialog(
            onDismissRequest = { showFoundDialog = false },
            title = { Text("确认找到这个宝藏？") },
            text = {
                Text("标记后会把它从附近列表沉底。可以带走它的坐标去同一个地点再埋一个。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showFoundDialog = false
                    scope.launch {
                        marking = true
                        runCatching { deps.treasureRepository.markFound(t.id) }
                        deps.navigator.toBury(t.point)
                    }
                }) { Text("再埋一个") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFoundDialog = false
                    scope.launch {
                        marking = true
                        runCatching { deps.treasureRepository.markFound(t.id) }
                        deps.navigator.back()
                    }
                }) { Text("直接离开") }
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatTime(ts: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    return "%04d-%02d-%02d %02d:%02d".format(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH),
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
    )
}
