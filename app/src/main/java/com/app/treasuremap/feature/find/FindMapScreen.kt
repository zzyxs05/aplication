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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.MarkerOptions
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.core.amap.AmapView

/**
 * 地图找宝页：以当前位置为中心展示所有宝藏点位，focusId 非空时聚焦到该宝藏。
 *
 * 定位不可用（未授权或取点失败）时不渲染地图，给出降级提示。
 * 打点与移镜统一在 [AMap] 就绪后执行，点位数据异步到达后再补一次。
 */
@Composable
fun FindMapScreen(deps: AppDependencies, focusId: String?) {
    val context = LocalContext.current
    var amap by remember { mutableStateOf<AMap?>(null) }
    var center by remember { mutableStateOf<GeoPoint?>(null) }
    var points by remember { mutableStateOf<List<Treasure>>(emptyList()) }
    var degraded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!locationPermissionGranted(context)) {
            degraded = true
            return@LaunchedEffect
        }
        val p = runCatching { deps.locationProvider.currentLocation() }.getOrNull()
        if (p == null) {
            degraded = true
            return@LaunchedEffect
        }
        center = p
        points = runCatching {
            deps.treasureRepository.listSortedByDistance(p).map { it.treasure }
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(amap, points, center) {
        val a = amap ?: return@LaunchedEffect
        a.clear()
        points.forEach { t ->
            a.addMarker(
                MarkerOptions()
                    .position(LatLng(t.point.lat, t.point.lng))
                    .title(if (t.status == TreasureStatus.FOUND) "已找到" else "第 ${t.ordinalInSpot} 次宝藏")
                    .snippet(t.message)
            )
        }
        val target = points.firstOrNull { it.id == focusId }?.point ?: center
        if (target != null) {
            a.moveCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(target.lat, target.lng),
                    if (points.any { it.id == focusId }) 17f else 15f,
                )
            )
        }
    }

    if (degraded) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "🗺️", fontSize = 40.sp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "无法获取定位，地图找宝需要当前位置",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = { deps.navigator.back() }) { Text("返回") }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmapView(
            modifier = Modifier.fillMaxSize(),
            onMapReady = { amap = it },
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { deps.navigator.back() }) { Text("←") }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = { deps.navigator.toFindList() }) { Text("列表") }
        }
    }
}
