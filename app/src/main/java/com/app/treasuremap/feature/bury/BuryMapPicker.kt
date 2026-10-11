package com.app.treasuremap.feature.bury

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.text.TextPaint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.app.treasuremap.contract.model.GeoPoint

/**
 * 埋藏选点地图：拖动标记决定埋在哪里，确认后把坐标交给调用方。
 *
 * 生命周期直接挂在本组件上（onCreate / onResume / onDestroy），
 * 因为高德只给传统 View，Compose 侧没有现成的生命周期桥。
 *
 * @param initialCenter 初始视野中心；为空时地图回落到高德的默认位置
 * @param onConfirm 确认选点。坐标是否可用由调用方校验并提示，本组件不拦截
 */
@Composable
fun BuryMapPicker(
    initialCenter: GeoPoint?,
    onConfirm: (GeoPoint) -> Unit,
    onCancel: () -> Unit,
) {
    // 标记当前落点。拖动结束后更新，确认时直接读它
    var markerPoint by remember { mutableStateOf(initialCenter) }
    var mapReady by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MapView(ctx).apply {
                        onCreate(Bundle())
                        onResume()
                        map?.let { amap ->
                            amap.uiSettings.isZoomControlsEnabled = false
                            initialCenter?.let { center ->
                                amap.moveCamera(
                                    CameraUpdateFactory.newLatLngZoom(
                                        LatLng(center.lat, center.lng),
                                        DEFAULT_ZOOM,
                                    )
                                )
                            }
                            amap.setOnMapLoadedListener {
                                // 没有初始坐标时（定位失败且没选过点）回落到地图当前中心，
                                // 否则标记不存在，用户永远点不了"就用这里"
                                val target = markerPoint
                                    ?: amap.cameraPosition?.target
                                        ?.let { GeoPoint(it.latitude, it.longitude) }
                                    ?: return@setOnMapLoadedListener

                                markerPoint = target
                                amap.addMarker(markerOptions(target))
                                mapReady = true
                            }
                            amap.setOnMarkerDragListener(object : AMap.OnMarkerDragListener {
                                override fun onMarkerDragStart(marker: Marker) = Unit

                                override fun onMarkerDrag(marker: Marker) {
                                    markerPoint = GeoPoint(marker.position.latitude, marker.position.longitude)
                                }

                                override fun onMarkerDragEnd(marker: Marker) {
                                    markerPoint = GeoPoint(marker.position.latitude, marker.position.longitude)
                                }
                            })
                        }
                    }
                },
                onReset = { view ->
                    runCatching {
                        view.onPause()
                        view.onDestroy()
                    }
                },
            )

            if (!mapReady && initialCenter == null) {
                Text(
                    text = "地图没有可用中心点，请先定位或稍后再试",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                text = markerPoint?.let { "选点：%.5f, %.5f".format(it.lat, it.lng) }
                    ?: "拖动标记到埋藏位置",
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("取消") }
                Button(
                    enabled = markerPoint != null,
                    onClick = {
                        markerPoint?.let { onConfirm(it) }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("就用这里") }
            }
        }
    }
}

private const val DEFAULT_ZOOM = 17f

/** 用当前位置画一枚图钉：项目没有矢量图标资源，自己画最省事 */
private fun markerOptions(point: GeoPoint): MarkerOptions =
    MarkerOptions()
        .position(LatLng(point.lat, point.lng))
        .draggable(true)
        .icon(BitmapDescriptorFactory.fromBitmap(pinBitmap()))

private fun pinBitmap(sizePx: Int = 96): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx * 0.72f
        textAlign = Paint.Align.CENTER
    }
    val metrics = textPaint.fontMetrics
    val baseline = sizePx / 2f - (metrics.ascent + metrics.descent) / 2f
    canvas.drawText("📍", sizePx / 2f, baseline, textPaint)
    return bitmap
}
