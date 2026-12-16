package com.app.treasuremap.feature.find

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.TreasureListItem
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.core.util.formatDistance

/**
 * 找宝藏列表页：定位后按距离展示附近宝藏，点击卡片进详情。
 *
 * 排序与"已找到沉底"由 repository 保证，本页只消费 [TreasureListItem.distanceMeters]。
 * 定位失败或未授权时降级为提示页，可重试或直接进地图找宝；observeChanges 驱动自动刷新。
 */
@Composable
fun FindListScreen(deps: AppDependencies) {
    val context = LocalContext.current
    var center by remember { mutableStateOf<GeoPoint?>(null) }
    var locating by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<TreasureListItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) {
            retryTick++
        } else {
            locating = false
            error = "未获得定位权限，无法按距离展示附近宝藏"
        }
    }

    LaunchedEffect(retryTick) {
        locating = true
        error = null
        if (!locationPermissionGranted(context)) {
            locating = false
            error = "需要定位权限才能按距离展示附近宝藏"
            return@LaunchedEffect
        }
        val point = runCatching { deps.locationProvider.currentLocation() }.getOrNull()
        locating = false
        if (point == null) {
            error = "定位失败，暂时拿不到当前位置"
            return@LaunchedEffect
        }
        center = point
        items = runCatching {
            deps.treasureRepository.listSortedByDistance(point)
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) {
        deps.treasureRepository.observeChanges().collect {
            center?.let { c ->
                items = runCatching {
                    deps.treasureRepository.listSortedByDistance(c)
                }.getOrDefault(emptyList())
            }
        }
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
                    text = "找宝藏",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "按距离排序，已找到的沉底",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { deps.navigator.toFindMap() }) { Text("🗺️ 地图") }
        }

        val message = error
        when {
            message != null -> DegradedHint(
                message = message,
                onRetry = {
                    if (locationPermissionGranted(context)) {
                        retryTick++
                    } else {
                        permissionLauncher.launch(LOCATION_PERMISSIONS)
                    }
                },
                onMap = { deps.navigator.toFindMap() },
            )

            locating -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "定位中…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "附近还没有宝藏，去埋一个吧",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                items(items, key = { it.treasure.id }) { item ->
                    TreasureCard(
                        item = item,
                        deps = deps,
                        onClick = { deps.navigator.toTreasureDetail(item.treasure.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DegradedHint(
    message: String,
    onRetry: () -> Unit,
    onMap: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.padding(28.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = "📡", fontSize = 40.sp)
                Spacer(Modifier.height(14.dp))
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(18.dp))
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("重试") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onMap, modifier = Modifier.fillMaxWidth()) {
                    Text("🗺️ 地图找宝")
                }
            }
        }
    }
}

@Composable
private fun TreasureCard(
    item: TreasureListItem,
    deps: AppDependencies,
    onClick: () -> Unit,
) {
    val treasure = item.treasure
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                TreasurePhoto(
                    photoRef = treasure.photoUrls.firstOrNull().orEmpty(),
                    deps = deps,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (treasure.name.isNotBlank()) {
                    Text(
                        text = treasure.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = treasure.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = treasure.message,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatDistance(item.distanceMeters),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (treasure.ordinalInSpot > 1) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "第 ${treasure.ordinalInSpot} 次宝藏",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    if (isRareTreasure(treasure)) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = "💎 稀有",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "埋藏者：${treasure.displayCreator}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (treasure.status == TreasureStatus.FOUND) {
                Text(
                    text = "已找到",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(
                    text = "›",
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}
