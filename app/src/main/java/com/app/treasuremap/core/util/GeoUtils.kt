package com.app.treasuremap.core.util

import com.app.treasuremap.contract.model.GeoPoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "同一地点"判定半径（米）。
 * 取 25m：阈值必须大于 GPS 误差，否则站在原地埋两次会被判成两个地点。
 */
const val SAME_SPOT_RADIUS_M = 25.0

/** 该半径内已有宝藏时，埋藏前弹"是否同一地点"确认 */
const val NEARBY_HINT_RADIUS_M = 50.0

private const val EARTH_RADIUS_M = 6371000.0
private const val METERS_PER_LAT_DEGREE = 111320.0

/** 两点间的球面距离（米） */
fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
    return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
}

/**
 * 从 [center] 沿 [bearingDeg] 方向偏移 [meters] 米。
 * 仅适用于百米级小范围（生成假数据、地图小范围打点）。
 */
fun offsetMeters(center: GeoPoint, meters: Double, bearingDeg: Double): GeoPoint {
    val rad = Math.toRadians(bearingDeg)
    val dLat = meters * cos(rad) / METERS_PER_LAT_DEGREE
    val dLng = meters * sin(rad) / (METERS_PER_LAT_DEGREE * cos(Math.toRadians(center.lat)))
    return GeoPoint(center.lat + dLat, center.lng + dLng)
}

/** 距离格式化：123 → "123m"，1234 → "1.2km" */
fun formatDistance(meters: Double): String = when {
    meters < 1000 -> "${meters.toInt()}m"
    meters < 10000 -> String.format("%.1fkm", meters / 1000)
    else -> "${(meters / 1000).toInt()}km"
}
