package com.app.treasuremap.feature.find

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.app.treasuremap.contract.model.GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 两个坐标点间的大圆距离（米）。feature/find 自算，不引用 core 的实现 */
internal fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
    val earthRadiusM = 6371000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val h = sin(dLat / 2) * sin(dLat / 2) +
        cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * earthRadiusM * atan2(sqrt(h), sqrt(1 - h))
}

/** 距离展示：1 公里内显示米，超过显示公里（保留一位小数） */
internal fun formatDistance(meters: Double): String =
    if (meters < 1000.0) "${meters.toInt()}m" else "%.1fkm".format(meters / 1000.0)

/** 定位权限清单与判定：精细或粗略任一授权即可 */
internal val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

internal fun locationPermissionGranted(context: Context): Boolean =
    LOCATION_PERMISSIONS.any { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
