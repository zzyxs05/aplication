package com.app.treasuremap.feature.footprint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** 足迹的两个视角 */
private enum class FootprintTab(val label: String, val emoji: String) {
    BURIED("我埋的", "📍"),
    FOUND("我找到的", "🏆"),
}

/** 时间轴的一行：日期分组标题，或一条宝藏 */
private sealed interface TimelineRow {
    data class DayHeader(val label: String) : TimelineRow
    data class Entry(val treasure: Treasure, val time: Long) : TimelineRow
}

/**
 * 我的足迹：我埋过的、我找到的，各自按时间倒序排成时间轴。
 *
 * 两个列表都由 repository 排好序，这里只负责按日期切段。
 * 埋藏或找到之后 observeChanges 会推一次，页面自动刷新。
 */
@Composable
fun FootprintScreen(deps: AppDependencies) {
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(FootprintTab.BURIED) }
    var buried by remember { mutableStateOf<List<Treasure>>(emptyList()) }
    var found by remember { mutableStateOf<List<Treasure>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        error = null

        val userId = deps.userRepository.currentUser()
        if (userId == null) {
            loading = false
            error = "还没有登录"
            return
        }

        val buriedResult = runCatching { deps.treasureRepository.listBuriedBy(userId) }
        val foundResult = runCatching { deps.treasureRepository.listFoundBy(userId) }
        loading = false

        if (buriedResult.isFailure || foundResult.isFailure) {
            error = "足迹加载失败，请检查网络后重试"
            return
        }
        buried = buriedResult.getOrDefault(emptyList())
        found = foundResult.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) {
        load()
        // 首帧 StateFlow 会推一次当前值，跳过它免得进页面连查两遍
        deps.treasureRepository.observeChanges().drop(1).collect { load() }
    }

    val rows = remember(tab, buried, found) { buildRows(tab, buried, found) }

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
                    text = "我的足迹",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "埋下 ${buried.size} 个 · 找到 ${found.size} 个",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        TabSwitch(
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                loading && rows.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "加载中…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                error != null -> EmptyState(
                    emoji = "📡",
                    text = error.orEmpty(),
                    action = "重试" to { scope.launch { load() } },
                )

                rows.isEmpty() -> EmptyState(
                    emoji = if (tab == FootprintTab.BURIED) "📍" else "🏆",
                    text = if (tab == FootprintTab.BURIED) {
                        "还没有埋过宝藏\n去首页埋下第一个吧"
                    } else {
                        "还没有找到过宝藏\n去列表里挑一个开始找"
                    },
                    action = when (tab) {
                        FootprintTab.BURIED -> "去埋宝藏" to { deps.navigator.toBury() }
                        FootprintTab.FOUND -> "去找宝藏" to { deps.navigator.toFindList() }
                    },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(rows) { row ->
                        when (row) {
                            is TimelineRow.DayHeader -> DayHeader(row.label)
                            is TimelineRow.Entry -> FootprintCard(
                                treasure = row.treasure,
                                time = row.time,
                                foundView = tab == FootprintTab.FOUND,
                                deps = deps,
                                onClick = { deps.navigator.toTreasureDetail(row.treasure.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabSwitch(
    selected: FootprintTab,
    onSelect: (FootprintTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FootprintTab.entries.forEach { item ->
            val active = item == selected
            Surface(
                onClick = { onSelect(item) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
                color = if (active) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = item.emoji, fontSize = 16.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        text = label,
        modifier = Modifier.padding(top = 10.dp, start = 4.dp, bottom = 2.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FootprintCard(
    treasure: Treasure,
    time: Long,
    foundView: Boolean,
    deps: AppDependencies,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                FootprintPhoto(
                    photoRef = treasure.photoUrls.firstOrNull().orEmpty(),
                    deps = deps,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = treasure.message,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = subtitleOf(treasure, time, foundView),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "›",
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun EmptyState(
    emoji: String,
    text: String,
    action: Pair<String, () -> Unit>,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = emoji, fontSize = 40.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = action.second) { Text(action.first) }
    }
}

private fun buildRows(
    tab: FootprintTab,
    buried: List<Treasure>,
    found: List<Treasure>,
): List<TimelineRow> {
    val timeline: List<Pair<Treasure, Long>> = when (tab) {
        FootprintTab.BURIED -> buried.map { it to it.createdAt }
        FootprintTab.FOUND -> found.map { it to (it.foundAt ?: 0L) }
    }

    val rows = mutableListOf<TimelineRow>()
    var lastDay: String? = null
    timeline.forEach { (treasure, time) ->
        val day = dayLabel(time)
        if (day != lastDay) {
            rows += TimelineRow.DayHeader(day)
            lastDay = day
        }
        rows += TimelineRow.Entry(treasure, time)
    }
    return rows
}

private fun subtitleOf(treasure: Treasure, time: Long, foundView: Boolean): String {
    val ordinal = if (treasure.ordinalInSpot > 1) " · 第 ${treasure.ordinalInSpot} 次" else ""
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

    if (foundView) {
        val note = if (!treasure.findNote.isNullOrBlank()) " · 已留一句话" else ""
        return "$clock$ordinal$note"
    }

    return if (treasure.status == TreasureStatus.FOUND) {
        "$clock$ordinal · 已被 ${treasure.foundBy ?: "别人"} 找到"
    } else {
        "$clock$ordinal · 等待发现"
    }
}

private fun dayLabel(ts: Long): String =
    SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(ts))
