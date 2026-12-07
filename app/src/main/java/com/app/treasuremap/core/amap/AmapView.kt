package com.app.treasuremap.core.amap

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.amap.api.maps.AMap
import com.amap.api.maps.MapView

/**
 * 高德 MapView 的 Compose 包装（高德只提供传统 View，用 AndroidView 桥接）。
 *
 * @param onMapReady 地图实例就绪回调；SDK 未初始化时 `MapView.map` 为 null，不会回调
 */
@Composable
fun AmapView(
    modifier: Modifier = Modifier,
    onMapReady: (AMap) -> Unit = {},
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            MapView(context).apply {
                onCreate(Bundle())
                onResume()
                map?.let { amap ->
                    // 只用双指缩放，不显示 +/- 按钮
                    amap.uiSettings.isZoomControlsEnabled = false
                    onMapReady(amap)
                }
            }
        },
        onRelease = { mapView ->
            runCatching {
                mapView.onPause()
                mapView.onDestroy()
            }
        },
    )
}
